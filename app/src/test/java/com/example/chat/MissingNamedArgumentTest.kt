package com.example.chat

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards a second statically checkable class of compile error: a named argument at a call site
 * that the callee does not declare.
 *
 * Why this exists. A CI run died on
 *
 *   ConversationRow.kt:436 No parameter with name 'role' found.
 *   HomeComponents.kt:177 No parameter with name 'role' found.
 *
 * Two kit composables were called with `role = ...` (and one with `fontScale = ...`) and their
 * declarations take `tone`/`size` instead. That is visible inside one repo without a compiler:
 * parse the declaration's parameters, then check every named argument at every call site.
 *
 * What it checks, and nothing else:
 *  - Only functions declared in this repo, at top level, whose name is declared exactly once, and
 *    which declare at least one parameter.
 *  - Only call sites where that declaration is in scope: same package, explicitly imported, or
 *    imported by wildcard, or the call itself is package-qualified.
 *  - Only arguments written as `name = value` at the top level of the call's argument list.
 *
 * What it deliberately skips, with the reason:
 *  - Overloaded names. Two declarations with the same name means the checker cannot know which
 *    one a call resolves to, so the whole name is skipped rather than guessed at.
 *  - Member functions (declared inside a class or object). They need a receiver to resolve, and
 *    a member named `items` or `weight` in one package is a different function from the Compose
 *    extension of the same name.
 *  - Calls qualified by something that is not a package path, such as `state.foo(...)`: that is a
 *    receiver, and which declaration it resolves to is a type-inference question.
 *  - Calls to a name imported from a foreign package (androidx, kotlinx, coil, java), and calls
 *    whose name is not in scope for this repo declaration.
 *  - Declarations with no parsed parameters: a zero-argument function cannot accept a named
 *    argument, so a hit there is this checker mis-resolving, not a real error.
 *  - Cross-module callees, extension receivers, default arguments resolved by position, generic
 *    inference, and anything whose declaration this parser cannot read (unbalanced brackets, a
 *    parameter list split by a construct it does not understand).
 *
 * Three false positives found while building it, and the guard that closes each one, so the next
 * person does not delete the guard as dead weight:
 *  - a call to a zero-argument `items()` in a lazy-list scope was reported against a top-level
 *    declaration the parser had picked up from somewhere unrelated. A function with no parameters
 *    cannot accept a named argument, so declarations with no parsed parameters are skipped.
 *  - a parameter written `@Suppress("UNUSED_PARAMETER") blur: Float = 16f` had its name eaten by
 *    the annotation and was then reported missing. Annotations are stripped wherever they appear in
 *    the parameter, not only at the start, with the name falling back to the last word before the
 *    colon if anything is still in front of it.
 *  - a char literal `'"'` appears in eight files under app/src/main. Read as the start of a string,
 *    it swallowed the code after it. Char literals are now read as literals.
 *
 * The blind spot is overloaded names: 69 names are declared more than once in this tree, across 160
 * declarations, and every call site to one of them is skipped rather than guessed at. On the tree
 * this was written against, no named argument at those call sites was declared by none of the
 * overloads, so nothing real was being hidden at that moment. A future call passing a name that no
 * overload declares would be missed here, and that is the price of not guessing.
 *
 * It is a tripwire for a mistake that has actually happened twice, not a type checker.
 *
 * The line it reports is the line the call starts on (the callee name), which is not always the
 * line the compiler names: the compiler points at the argument, this points at the call.
 */
class MissingNamedArgumentTest {

    private val repoPackage = "com.example.chat"

    private class Decl(val params: List<String>, val packageName: String)

    @Test
    fun everyNamedArgumentExistsOnTheCallee() {
        val roots = sourceRoots()
        if (roots.isEmpty()) return
        val files = mutableListOf<File>()
        for (root in roots) {
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { files.add(it) }
        }
        val raw = mutableMapOf<File, String>()
        val live = mutableMapOf<File, String>()
        for (file in files) {
            val text = file.readText()
            raw[file] = text
            live[file] = liveSource(text)
        }

        val declared = mutableMapOf<String, MutableList<Decl>>()
        for (file in files) {
            val text = live.getValue(file)
            val packageName = packageOf(raw.getValue(file))
            for (decl in declarations(text)) {
                val list = declared.getOrPut(decl.first) { mutableListOf() }
                list.add(Decl(decl.second, packageName))
            }
        }
        val single = mutableMapOf<String, Decl>()
        for ((name, list) in declared) {
            if (list.size == 1 && list[0].params.isNotEmpty()) single[name] = list[0]
        }

        val problems = mutableListOf<String>()
        for (file in files) {
            val text = live.getValue(file)
            val filePackage = packageOf(raw.getValue(file))
            val imports = importsOf(raw.getValue(file))
            val wildcards = wildcardImportsOf(raw.getValue(file))
            val callPattern = Regex("([\\w.]+)\\s*\\(")
            for (match in callPattern.findAll(text)) {
                val dotted = match.groupValues[1]
                val name = if (dotted.contains('.')) dotted.substringAfterLast('.') else dotted
                val decl = single[name] ?: continue
                val qualifier = if (dotted.contains('.')) dotted.substringBeforeLast('.') else ""
                if (qualifier.isNotEmpty() && !qualifier.startsWith(repoPackage)) continue
                val imported = imports[name]
                if (imported != null && !imported.startsWith(repoPackage)) continue
                val inScope = qualifier == decl.packageName ||
                    decl.packageName == filePackage ||
                    imported == decl.packageName + "." + name ||
                    wildcards.contains(decl.packageName)
                if (!inScope) continue
                val open = match.range.last
                val close = matchingBracket(text, open)
                if (close < 0) continue
                val named = namedArguments(text.substring(open + 1, close))
                if (named.isEmpty()) continue
                for (argument in named) {
                    if (!decl.params.contains(argument)) {
                        val line = text.substring(0, match.range.first).count { it == '\n' } + 1
                        problems.add(
                            file.path + ":" + line + " calls " + name + "(...) with " + argument +
                                " = ..., which it does not declare. It declares: " +
                                decl.params.joinToString(", ")
                        )
                    }
                }
            }
        }

        assertTrue(
            "A named argument does not exist on the callee. Remove it, or rename it to one of the\n" +
                "parameters listed below:\n" + problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    /** Top-level `fun name(...)` declarations, with their parameter names. Member functions are
     *  skipped: they need a receiver to resolve. */
    private fun declarations(text: String): List<Pair<String, List<String>>> {
        val depth = IntArray(text.length + 1)
        var current = 0
        for (i in text.indices) {
            depth[i] = current
            val c = text[i]
            if (c == '{') current++
            if (c == '}') current--
        }
        val out = mutableListOf<Pair<String, List<String>>>()
        for (match in Regex("\\bfun\\s+(?:<[^>]*>\\s*)?(?:([\\w.]+)\\.)?(\\w+)\\s*\\(").findAll(text)) {
            if (depth[match.range.first] != 0) continue
            val open = match.range.last
            val close = matchingBracket(text, open)
            if (close < 0) continue
            out.add(match.groupValues[2] to parameterNames(text.substring(open + 1, close)))
        }
        return out
    }

    private fun parameterNames(parameters: String): List<String> {
        val names = mutableListOf<String>()
        for (part in splitTopLevel(parameters)) {
            val cleaned = part.trim()
                .replace(Regex("@\\w+(\\([^)]*\\))?"), "")
                .replace(Regex("^(vararg|noinline|crossinline|val|var)\\s+"), "")
                .trim()
            val colon = cleaned.indexOf(':')
            if (colon <= 0) continue
            var name = cleaned.substring(0, colon).trim()
            if (!name.all { it.isLetterOrDigit() || it == '_' }) {
                // An annotation the regex above could not match leaves text in front of the name.
                name = name.split(' ', '\n', '\t').lastOrNull { it.isNotEmpty() } ?: name
            }
            if (name.isNotEmpty() && name.all { it.isLetterOrDigit() || it == '_' }) names.add(name)
        }
        return names
    }

    /** Arguments written as `name = value` at the top level of an argument list. */
    private fun namedArguments(arguments: String): List<String> {
        val out = mutableListOf<String>()
        for (part in splitTopLevel(arguments)) {
            val match = Regex("^\\s*(\\w+)\\s*=(?!=)").find(part) ?: continue
            out.add(match.groupValues[1])
        }
        return out
    }

    /** Splits on commas that are not inside brackets. `<` and `>` are tracked only to keep a
     *  generic type argument with a comma in it together, and `->` is removed first so a lambda
     *  type cannot close that count early. */
    private fun splitTopLevel(text: String): List<String> {
        val cleaned = text.replace("->", "\u2192")
        val parts = mutableListOf<String>()
        val buffer = StringBuilder()
        var depth = 0
        for (c in cleaned) {
            if (c == '(' || c == '[' || c == '{') depth++
            if (c == ')' || c == ']' || c == '}') depth--
            if (c == ',' && depth == 0) {
                parts.add(buffer.toString())
                buffer.setLength(0)
            } else {
                buffer.append(c)
            }
        }
        parts.add(buffer.toString())
        val merged = mutableListOf<String>()
        var pending = StringBuilder()
        var openAngles = 0
        for (part in parts) {
            if (pending.isNotEmpty()) pending.append(',')
            pending.append(part)
            openAngles += part.count { it == '<' } - part.count { it == '>' }
            if (openAngles <= 0) {
                merged.add(pending.toString())
                pending = StringBuilder()
                openAngles = 0
            }
        }
        if (pending.isNotEmpty()) merged.add(pending.toString())
        return merged.filter { it.isNotBlank() }
    }

    /** Index of the bracket that closes the one at [open], or -1. */
    private fun matchingBracket(text: String, open: Int): Int {
        val opener = text[open]
        val closer = when (opener) {
            '(' -> ')'
            '{' -> '}'
            '[' -> ']'
            else -> return -1
        }
        var depth = 0
        for (i in open until text.length) {
            if (text[i] == opener) depth++
            if (text[i] == closer) {
                depth--
                if (depth == 0) return i
            }
        }
        return -1
    }

    /** Comments and string contents removed, line structure preserved. */
    private fun liveSource(source: String): String {
        val out = StringBuilder()
        var i = 0
        while (i < source.length) {
            if (source.startsWith("//", i)) {
                val end = source.indexOf('\n', i)
                i = if (end < 0) source.length else end
            } else if (source.startsWith("/*", i)) {
                val end = source.indexOf("*/", i + 2)
                val stop = if (end < 0) source.length else end + 2
                out.append("\n".repeat(source.substring(i, stop).count { it == '\n' }))
                i = stop
            } else if (source.startsWith("\"\"\"", i)) {
                val end = source.indexOf("\"\"\"", i + 3)
                val stop = if (end < 0) source.length else end + 3
                out.append("\"\"")
                out.append("\n".repeat(source.substring(i, stop).count { it == '\n' }))
                i = stop
            } else if (source[i] == '\'') {
                // A char literal such as '"' would otherwise be read as the start of a string.
                var j = i + 1
                if (j < source.length && source[j] == '\\') j++
                j++
                if (j < source.length && source[j] == '\'') j++
                out.append("''")
                i = j
            } else if (source[i] == '"') {
                var j = i + 1
                while (j < source.length && source[j] != '"') {
                    if (source[j] == '\\') j++
                    j++
                }
                out.append("\"\"")
                i = j + 1
            } else {
                out.append(source[i])
                i++
            }
        }
        return out.toString().lines().joinToString("\n") {
            if (it.trimStart().startsWith("//")) "" else it
        }
    }

    private fun packageOf(source: String): String {
        val match = Regex("^package\\s+([\\w.]+)", RegexOption.MULTILINE).find(source) ?: return ""
        return match.groupValues[1]
    }

    private fun importsOf(source: String): Map<String, String> {
        val out = mutableMapOf<String, String>()
        for (match in Regex("^import\\s+([\\w.]+)(?:\\s+as\\s+(\\w+))?", RegexOption.MULTILINE).findAll(source)) {
            val full = match.groupValues[1]
            if (full.endsWith(".*")) continue
            val alias = match.groupValues[2]
            out[if (alias.isNotEmpty()) alias else full.substringAfterLast('.')] = full
        }
        return out
    }

    private fun wildcardImportsOf(source: String): Set<String> {
        val out = mutableSetOf<String>()
        for (match in Regex("^import\\s+([\\w.]+)\\.\\*", RegexOption.MULTILINE).findAll(source)) {
            out.add(match.groupValues[1])
        }
        return out
    }

    private fun sourceRoots(): List<File> =
        listOf("app/src/main/kotlin", "app/src/main/java", "src/main/kotlin", "src/main/java")
            .map { File(it) }
            .filter { it.isDirectory }
}
