package com.example.chat

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards one exact class of compile error: an extension function called with a receiver whose
 * import is missing.
 *
 * Why this exists. Two CI runs were spent on missing imports, and both defects were the same
 * shape. `permits.withPermit { ... }` in ConversationsRepository imported
 * `kotlinx.coroutines.sync.Mutex` and `withLock` but not `withPermit`. `store.revision
 * .collectAsStateWithLifecycle()` in HomeTagFilters had its import inserted inside a large
 * block comment that archives an older copy of the file, so the live source had no import at
 * all. A name-based sweep of the whole tree found those two and 141 other candidates, and every
 * one of the others was a false positive: `Flow.collect` resolves through SAM conversion to the
 * `FlowCollector` member, `ConversationDispatchLocks.withLock` is a member rather than the Mutex
 * extension, `CallPipActivity.launch` is a companion function, and every `Icons.Outlined.Call`
 * is a member of the Icons object.
 *
 * So this check does not try to find unknown problems. It checks a short list of extension
 * functions that are easy to forget and that have no same-name member to be confused with, and
 * it fails naming the file, the line and the import to type. Adding a symbol is a one-line
 * change to [guardedExtensions] and nothing else.
 *
 * What it cannot see, by design: any symbol whose name is also a member on the receiver it is
 * called on, extension properties (no parentheses to match), symbols reached through a
 * typealias, aliased imports, anything that needs type inference to resolve, API-level
 * availability, and wrong-overload resolution. It is a tripwire for a known mistake, not a
 * compiler.
 *
 * Two deliberate limits:
 *  - A file that declares its own function or property with a guarded name is skipped for that
 *    name, because the call is then local. BubblePreview.kt declares a composable `sample()`,
 *    which is why the exclusion exists. The cost is that a file declaring `sample` and also
 *    calling the flow `sample` would not be caught.
 *  - `filterNotNull` is NOT guarded: it exists both as a Kotlin stdlib extension on Iterable
 *    (no import needed) and as a flow extension, so guarding it would fail on ordinary list
 *    code. The flow form is left to the compiler.
 */
class MissingExtensionImportTest {

    /** Symbol name to the import it needs. The only place to change the check. */
    private val guardedExtensions: List<Pair<String, String>> = listOf(
        "withPermit" to "kotlinx.coroutines.sync.withPermit",
        "repeatOnLifecycle" to "androidx.lifecycle.repeatOnLifecycle",
        "collectAsStateWithLifecycle" to "androidx.lifecycle.compose.collectAsStateWithLifecycle",
        "rememberUpdatedState" to "androidx.compose.runtime.rememberUpdatedState",
        "derivedStateOf" to "androidx.compose.runtime.derivedStateOf",
        "produceState" to "androidx.compose.runtime.produceState",
        "withTimeoutOrNull" to "kotlinx.coroutines.withTimeoutOrNull",
        "currentCoroutineContext" to "kotlinx.coroutines.currentCoroutineContext",
        "CompletableDeferred" to "kotlinx.coroutines.CompletableDeferred",
        "awaitClose" to "kotlinx.coroutines.channels.awaitClose",
        "awaitAll" to "kotlinx.coroutines.awaitAll",
        "debounce" to "kotlinx.coroutines.flow.debounce",
        "distinctUntilChanged" to "kotlinx.coroutines.flow.distinctUntilChanged",
        "sample" to "kotlinx.coroutines.flow.sample",
    )

    @Test
    fun everyGuardedExtensionIsImportedWhereItIsUsed() {
        val roots = sourceRoots()
        if (roots.isEmpty()) return
        val problems = mutableListOf<String>()
        for (root in roots) {
            root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
                val live = liveSource(file.readText())
                val declared = declaredNames(live)
                for ((symbol, import) in guardedExtensions) {
                    if (symbol in declared) continue
                    if (!uses(symbol).containsMatchIn(live)) continue
                    if (live.contains("import $import\n") || live.endsWith("import $import")) continue
                    if (live.contains("$import(") || live.contains("$import {")) continue
                    if (live.contains("import " + import.substringBeforeLast('.') + ".*")) continue
                    val line = live.lines().indexOfFirst { uses(symbol).containsMatchIn(it) } + 1
                    problems += file.path + ":" + line + " uses " + symbol + " but does not import " + import
                }
            }
        }
        assertTrue(
            "A guarded extension is used without its import. Type the import named on each line below.\n" +
                problems.joinToString("\n"),
            problems.isEmpty(),
        )
    }

    /** A call with or without a receiver: `withPermit {` and `permits.withPermit {` both count.
     *  A fully qualified call is handled by the caller, not here. */
    private fun uses(symbol: String) = Regex("(?<![\\w])" + Regex.escape(symbol) + "\\s*[({]")

    /** Names this file declares itself, so a local function or property of the same name is not
     *  mistaken for an unimported extension. */
    private fun declaredNames(live: String): Set<String> =
        Regex("(?:fun|val|var|class|object|interface|typealias)\\s+(?:<[^>]*>\\s*)?(\\w+)")
            .findAll(live).map { it.groupValues[1] }.toSet()

    /** Block comments and full-line `//` comments removed, so archived copies of old sources do
     *  not count as uses. This tree carries large ones, and an import parked inside one is
     *  exactly how one of the two defects happened. */
    private fun liveSource(raw: String): String {
        val withoutBlocks = StringBuilder()
        var i = 0
        while (i < raw.length) {
            if (raw.startsWith("/*", i)) {
                val end = raw.indexOf("*/", i + 2)
                i = if (end < 0) raw.length else end + 2
            } else {
                withoutBlocks.append(raw[i])
                i++
            }
        }
        return withoutBlocks.toString().lines()
            .joinToString("\n") { if (it.trimStart().startsWith("//")) "" else it }
    }

    private fun sourceRoots(): List<File> =
        listOf("app/src/main/kotlin", "app/src/main/java", "src/main/kotlin", "src/main/java")
            .map { File(it) }
            .filter { it.isDirectory }
}
