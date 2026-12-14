package com.example.chat

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Stops the drift growing while the screens migrate onto the token layer.
 *
 * The audit measured 602 colour literals, 498 `Color.White`/`Color.Black`, 1,374 font sizes, 860
 * rounded-corner literals and 9,722 dp values in this module, 36.9% of them off any grid. A design
 * system that is only a document loses to that, so this test is the ratchet: the counts may fall as
 * screens migrate, and they may not rise.
 *
 * Baselines were measured on `92b09d76` with commented-out lines stripped, plus 2% headroom so a
 * counting difference between this scanner and the audit's cannot fail the build on day one. When a
 * migration commit lowers a count, lower the baseline in the same commit; that is how the ratchet
 * tightens rather than staying at today's number.
 *
 * The scanner looks at `app/src/main/kotlin`. If the sources are not visible from the test working
 * directory (an IDE running the class in isolation), the test returns rather than failing, because a
 * guard that fails for the wrong reason gets deleted.
 */
class DesignSystemGuardTest {

    private data class Rule(val name: String, val regex: Regex, val baseline: Int, val fix: String)

    private val rules = listOf(
        Rule(
            name = "colour literal",
            regex = Regex("""Color\(0x|Color\.White\b|Color\.Black\b"""),
            baseline = 841,
            fix = "read the role from AppColors/ChatColors (or SemanticPalette for a derived one)",
        ),
        Rule(
            name = "font size literal",
            regex = Regex("""fontSize\s*=\s*\d+(?:\.\d+)?\.sp"""),
            baseline = 1188,
            fix = "pass a ChatyTypeRole to ChatyText instead of a size",
        ),
        Rule(
            name = "radius literal",
            regex = Regex("""RoundedCornerShape\(\d+(?:\.\d+)?\.dp\)"""),
            baseline = 773,
            fix = "use a ChatyRadius value (tail, innerStacked, modal, media, card, input, bubble, sheet, full)",
        ),
        Rule(
            name = "dp literal",
            regex = Regex("""(?<![\w.])\d+(?:\.\d+)?\.dp\b"""),
            baseline = 8703,
            fix = "use a ChatySpacing step",
        ),
    )

    @Test
    fun noTokenLiteralGrowsBeyondItsBaseline() {
        val root = sourceRoot() ?: return
        val counts = rules.associateWith { 0 }.toMutableMap()
        root.walkTopDown().filter { it.isFile && it.extension == "kt" }.forEach { file ->
            val live = file.readLines()
                .joinToString("\n") { line -> if (line.trimStart().startsWith("//")) "" else line }
            for (rule in rules) {
                counts[rule] = counts.getValue(rule) + rule.regex.findAll(live).count()
            }
        }
        val grown = rules.filter { counts.getValue(it) > it.baseline }
        val report = rules.joinToString("\n") { r ->
            "  " + r.name + ": " + counts.getValue(r) + " (baseline " + r.baseline + ")"
        }
        assertTrue(
            "Token literals grew past their baseline. Use the token layer instead of a literal:\n" +
                grown.joinToString("\n") { "  " + it.name + " -> " + it.fix } +
                "\n\nCounts now:\n" + report,
            grown.isEmpty(),
        )
    }

    @Test
    fun theScalesExistWhereTheGuardPointsAt() {
        // Cheap tripwire: if the token objects are renamed or deleted, the guard's advice is a lie.
        val root = sourceRoot() ?: return
        val kit = File(root, "com/example/chat/ui/kit")
        for (name in listOf(
            "ChatyTypeScale.kt", "ChatySpacing.kt", "ChatyRadius.kt", "ChatyElevation.kt", "ChatyComponentState.kt",
        )) {
            assertTrue(name + " is missing from " + kit.path, File(kit, name).isFile)
        }
    }

    /** The module's main Kotlin source root, or null when the test cannot see it. */
    private fun sourceRoot(): File? {
        val candidates = listOf("src/main/kotlin", "app/src/main/kotlin", "../app/src/main/kotlin")
        return candidates.map { File(it) }.firstOrNull { it.isDirectory }
    }
}
