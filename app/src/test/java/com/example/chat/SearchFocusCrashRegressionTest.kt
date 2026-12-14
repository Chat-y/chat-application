package com.example.chat

import java.io.File
import org.junit.Test
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

/** Tapping Search closed the app: FocusRequester.requestFocus() ran inside the click
 *  handler before the search field was composed ("FocusRequester is not initialized").
 *  Focus must be requested from an effect, guarded, after the field is attached. */
class SearchFocusCrashRegressionTest {
    private fun src(rel: String): String {
        val roots = listOf("app/src/main/kotlin/com/example/chat/ui/", "src/main/kotlin/com/example/chat/ui/")
        return roots.map { File(it + rel) }.first { it.exists() }.readText()
    }

    @Test
    fun homeSearchToggleDoesNotRequestFocusInClickHandler() {
        val s = src("chats/ChatsHomeScreen.kt")
        assertFalse(Regex("""onToggleSearch\s*=\s*\{[^}]*requestFocus""").containsMatchIn(s))
        assertTrue(s.contains("LaunchedEffect(isSearchOpen)"))
    }

    @Test
    fun allSearchFocusRequestsAreGuarded() {
        listOf("chats/ChatsHomeScreen.kt", "search/GlobalSearchScreen.kt", "chats/ChatDetailScreen.kt").forEach {
            val lines = SourceTree.liveCode(src(it)).lines()
            lines.forEachIndexed { index, l ->
                if (l.contains(".requestFocus()"))
                    assertTrue("$it: $l", l.contains("runCatching") || insideExpectedFailureGuard(lines, index))
            }
        }
    }

    /** A request inside `try { ... } catch (e: IllegalStateException)` is guarded exactly like runCatching. */
    private fun insideExpectedFailureGuard(lines: List<String>, index: Int): Boolean {
        val window = (maxOf(0, index - 8) until minOf(lines.size, index + 8))
        val tryAt = window.filter { it < index }.lastOrNull { lines[it].trim().startsWith("try") }
        val catchAt = window.filter { it > index }.firstOrNull {
            lines[it].trim().startsWith("} catch") && lines[it].contains("IllegalStateException")
        }
        return tryAt != null && catchAt != null
    }
}
