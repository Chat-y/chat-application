package com.example.chat.ui.chats.detail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiPanelModelTest {
    private fun cache(): EmojiRecentCache {
        var tick = 0L
        return EmojiRecentCache(store = EmojiRecentStore.InMemory(), now = { ++tick }).apply { initialize() }
    }

    // --- Frequently used ---

    @Test fun frequentIsMostUsedFirstAndTiesKeepMostRecentFirst() {
        val c = cache()
        repeat(3) { c.recordUsage("😂", "joy") }
        c.recordUsage("👍", "thumbs up")
        repeat(2) { c.recordUsage("❤️", "heart") }
        c.recordUsage("🙏", "folded hands")
        assertEquals(listOf("😂", "❤️", "🙏", "👍"), c.frequent().map { it.unicode })
        assertEquals(listOf(3, 2, 1, 1), c.frequent().map { it.useCount })
        // Recents stay most-recently-used first.
        assertEquals("🙏", c.items().first().unicode)
    }

    @Test fun countsSurviveTheStoreAndOldEntriesReadAsOneUse() {
        val store = EmojiRecentStore.InMemory()
        val first = EmojiRecentCache(store = store).apply { initialize() }
        repeat(4) { first.recordUsage("🔥", "fire") }
        first.recordUsage("😀", "grinning")
        val second = EmojiRecentCache(store = store).apply { initialize() }
        assertEquals("🔥", second.frequent().first().unicode)
        assertEquals(4, second.frequent().first().useCount)

        val legacy = EmojiRecentStore.InMemory().apply { save("""[{"unicode":"😀","label":"grinning","ts":5}]""") }
        val old = EmojiRecentCache(store = legacy).apply { initialize() }
        assertEquals(1, old.items().single().useCount)
    }

    @Test fun fullListDropsTheLeastUsedNotAFavourite() {
        val c = cache()
        repeat(5) { c.recordUsage("⭐", "star") }
        for (i in 1..40) c.recordUsage("e$i", "emoji $i")
        assertEquals(EmojiRecentCache.MAX_CAPACITY, c.items().size)
        assertEquals("⭐", c.frequent().first().unicode)
        assertTrue(c.items().any { it.unicode == "e40" })
    }

    @Test fun accountsKeepSeparateKeysAndTheOldKeyStays() {
        assertEquals("chaty_recent_emojis_v1", EmojiRecentCache.PREF_KEY)
        assertEquals(EmojiRecentCache.PREF_KEY, EmojiRecentStore.accountKey(""))
        val a = EmojiRecentStore.accountKey("user-a")
        val b = EmojiRecentStore.accountKey("user-b")
        assertTrue(a.startsWith(EmojiRecentCache.PREF_KEY + "_"))
        assertFalse(a == b)
        assertEquals(a, EmojiRecentStore.accountKey("user-a"))
    }

    // --- Sections and the category row ---

    @Test fun noFrequentSectionWhenNothingWasUsed() {
        val sections = EmojiPanelModel.sections(emptyList(), EmojiPanelModel.categorySections())
        assertEquals(EmojiSectionId.smileys, sections.first().id)
        assertFalse(sections.any { it.id == EmojiSectionId.frequent })
    }

    @Test fun sectionsComeInGboardOrderWithFrequentFirst() {
        val c = cache()
        c.recordUsage("😂", "joy")
        val sections = EmojiPanelModel.sections(c.frequent(), EmojiPanelModel.categorySections())
        assertEquals(EmojiSectionId.entries.toList(), sections.map { it.id })
        assertEquals("😂", sections.first().entries.single().emoji)
    }

    @Test fun smileysAndPeopleAreSplitAtWavingHand() {
        val (smileys, people) = EmojiPanelModel.splitSmileysAndPeople(EmojiCatalog.smileys)
        assertEquals("👋", people.first().emoji)
        assertTrue(smileys.isNotEmpty())
        assertEquals(EmojiCatalog.smileys.size, smileys.size + people.size)
        assertFalse(smileys.any { it.emoji == "👋" })
    }

    @Test fun headerIndexAndSectionAtMapBothWays() {
        val e = { s: String -> EmojiEntry(s, s) }
        val layout = EmojiGridLayout(listOf(
            EmojiSection(EmojiSectionId.frequent, listOf(e("a"), e("b"))),
            EmojiSection(EmojiSectionId.smileys, listOf(e("c"))),
            EmojiSection(EmojiSectionId.people, emptyList()),
            EmojiSection(EmojiSectionId.animals, listOf(e("d"), e("e"), e("f"))),
        ))
        // [H frequent, a, b, H smileys, c, H animals, d, e, f]
        assertEquals(9, layout.items.size)
        assertEquals(listOf(EmojiSectionId.frequent, EmojiSectionId.smileys, EmojiSectionId.animals), layout.sectionIds)
        assertEquals(0, layout.headerIndex(EmojiSectionId.frequent))
        assertEquals(3, layout.headerIndex(EmojiSectionId.smileys))
        assertEquals(5, layout.headerIndex(EmojiSectionId.animals))
        assertEquals(-1, layout.headerIndex(EmojiSectionId.people))
        assertEquals(-1, layout.headerIndex(EmojiSectionId.flags))
        val expected = listOf(0, 0, 0, 3, 3, 5, 5, 5, 5)
        expected.forEachIndexed { i, header -> assertEquals(layout.items[header].section, layout.sectionAt(i)) }
        assertTrue(layout.items[3] is EmojiGridItem.Header)
        assertEquals(EmojiSectionId.animals, layout.sectionAt(999))
        assertNull(layout.sectionAt(-1))
        assertNull(EmojiGridLayout(emptyList()).sectionAt(0))
    }

    @Test fun everyRealSectionHeaderMapsBackToItself() {
        val c = cache()
        c.recordUsage("😂", "joy")
        val layout = EmojiGridLayout(EmojiPanelModel.sections(c.frequent(), EmojiPanelModel.categorySections()))
        for (id in layout.sectionIds) {
            val at = layout.headerIndex(id)
            assertEquals(id, layout.sectionAt(at))
            assertEquals(id, layout.sectionAt(at + 1))
            if (at > 0) assertTrue(layout.sectionAt(at - 1) != id)
        }
    }

    @Test fun searchFindsByNameOnce() {
        val found = EmojiPanelModel.search("  Thumbs ", EmojiPanelModel.categorySections())
        assertTrue(found.any { it.emoji == "👍" })
        assertEquals(found.size, found.distinctBy { it.emoji }.size)
        assertTrue(EmojiPanelModel.search(" ", EmojiPanelModel.categorySections()).isEmpty())
    }

    // --- Cursor edits ---

    @Test fun insertGoesAtTheCursorAndReplacesASelection() {
        assertEquals(ComposerEdit("hi😀 there", 4), ComposerEditing.insert("hi there", 2, 2, "😀"))
        assertEquals(ComposerEdit("hi😀", 4), ComposerEditing.insert("hi there", 2, 8, "😀"))
        assertEquals(ComposerEdit("ab👍", 4), ComposerEditing.insert("ab", 99, 99, "👍"))
    }

    @Test fun backspaceRemovesOneWholeEmoji() {
        val family = "👨‍👩‍👧"
        assertEquals(ComposerEdit("hi", 2), ComposerEditing.backspace("hi$family", 2 + family.length, 2 + family.length))
        assertEquals(ComposerEdit("a", 1), ComposerEditing.backspace("a👍🏽", 5, 5))
        assertEquals(ComposerEdit("x", 1), ComposerEditing.backspace("x🇮🇳", 5, 5))
        assertEquals(ComposerEdit("b", 0), ComposerEditing.backspace("ab", 1, 1))
        assertEquals(ComposerEdit("ad", 1), ComposerEditing.backspace("abcd", 1, 3))
        assertNull(ComposerEditing.backspace("abc", 0, 0))
    }

    @Test fun selectionStateFallsBackToTheEndForOtherText() {
        val state = ComposerSelectionState()
        assertEquals(5 to 5, state.selectionFor("hello"))
        state.update("hello", 2, 2)
        assertEquals(2 to 2, state.selectionFor("hello"))
        val edit = ComposerEditing.insert("hello", 2, 2, "😀")
        state.expect(edit)
        assertEquals(4 to 4, state.selectionFor(edit.text))
        assertEquals(4, state.cursorFor(edit.text))
    }

    // --- Panel height ---

    @Test fun panelMatchesTheKeyboardOnceKnown() {
        assertEquals(300f, EmojiPanelLayout.panelHeightDp(300f, 800f), 0.01f)
        assertEquals(320f, EmojiPanelLayout.panelHeightDp(0f, 800f), 0.01f)
        assertEquals(260f, EmojiPanelLayout.panelHeightDp(0f, 500f), 0.01f)
        assertEquals(340f, EmojiPanelLayout.panelHeightDp(700f, 1000f), 0.01f)
        assertEquals(100f, EmojiPanelLayout.visibleHeightDp(300f, 200f), 0.01f)
        assertEquals(0f, EmojiPanelLayout.visibleHeightDp(300f, 400f), 0.01f)
    }
}
