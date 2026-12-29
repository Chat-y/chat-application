package com.example.chat.ui.chats.detail

/** Sections of the in-chat emoji panel, in the order the panel shows them (as Gboard does). */
enum class EmojiSectionId(val title: String) {
    frequent("Frequently used"),
    smileys("Smileys & Emotions"),
    people("People"),
    animals("Animals & Nature"),
    food("Food & Drink"),
    travel("Travel & Places"),
    activities("Activities"),
    objects("Objects"),
    symbols("Symbols"),
    flags("Flags"),
}

data class EmojiSection(val id: EmojiSectionId, val entries: List<EmojiEntry>)

/** One cell of the panel's single scrolling grid: a small section header (full row) or an emoji. */
sealed interface EmojiGridItem {
    val section: EmojiSectionId

    data class Header(override val section: EmojiSectionId) : EmojiGridItem
    data class Emoji(val entry: EmojiEntry, override val section: EmojiSectionId) : EmojiGridItem
}

/** The flattened grid plus the index where each section's header sits, so the category row can jump to a section
 *  and highlight the section in view while scrolling. */
class EmojiGridLayout(sections: List<EmojiSection>) {
    val items: List<EmojiGridItem>
    val sectionIds: List<EmojiSectionId>
    private val starts: IntArray

    init {
        val list = ArrayList<EmojiGridItem>()
        val ids = ArrayList<EmojiSectionId>()
        val startList = ArrayList<Int>()
        sections.filter { it.entries.isNotEmpty() }.forEach { section ->
            ids += section.id
            startList += list.size
            list += EmojiGridItem.Header(section.id)
            section.entries.forEach { list += EmojiGridItem.Emoji(it, section.id) }
        }
        items = list
        sectionIds = ids
        starts = startList.toIntArray()
    }

    /** Grid index of the section's header, or -1 when the section is not shown. */
    fun headerIndex(id: EmojiSectionId): Int {
        val at = sectionIds.indexOf(id)
        return if (at < 0) -1 else starts[at]
    }

    /** Section that owns the grid cell at [index] (the first visible cell gives the section in view). */
    fun sectionAt(index: Int): EmojiSectionId? {
        if (starts.isEmpty() || index < 0) return null
        var lo = 0
        var hi = starts.size - 1
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (starts[mid] <= index) lo = mid else hi = mid - 1
        }
        return sectionIds[lo]
    }
}

object EmojiPanelModel {
    /** Unicode's People & Body group starts here; the catalog keeps it inside Smileys & People. */
    const val PEOPLE_START = "👋"

    /** Splits the catalog's merged "Smileys & People" list into Smileys & Emotions and People. */
    fun splitSmileysAndPeople(merged: List<EmojiEntry>): Pair<List<EmojiEntry>, List<EmojiEntry>> {
        val cut = merged.indexOfFirst { it.emoji == PEOPLE_START }
        return if (cut < 0) merged to emptyList() else merged.subList(0, cut) to merged.subList(cut, merged.size)
    }

    /** The fixed category sections, Gboard order. [keep] drops emoji the phone cannot draw; [preferFirst] moves
     *  emoji to the front of their own section (Chaty Animated's emoji, owner request of 2026-12-25). */
    fun categorySections(
        keep: (EmojiEntry) -> Boolean = { true },
        preferFirst: (EmojiEntry) -> Boolean = { false },
    ): List<EmojiSection> {
        val (smileys, people) = splitSmileysAndPeople(EmojiCatalog.smileys)
        fun section(id: EmojiSectionId, list: List<EmojiEntry>) =
            EmojiSection(id, list.filter(keep).sortedByDescending(preferFirst))
        return listOf(
            section(EmojiSectionId.smileys, smileys),
            section(EmojiSectionId.people, people),
            section(EmojiSectionId.animals, EmojiCatalog.animals),
            section(EmojiSectionId.food, EmojiCatalog.food),
            section(EmojiSectionId.travel, EmojiCatalog.travel),
            section(EmojiSectionId.activities, EmojiCatalog.activities),
            section(EmojiSectionId.objects, EmojiCatalog.objects),
            section(EmojiSectionId.symbols, EmojiCatalog.symbols),
            section(EmojiSectionId.flags, EmojiCatalog.flags),
        )
    }

    /** Frequently used first (only when there is something in it), then the categories. */
    fun sections(frequent: List<RecentEmojiItem>, categories: List<EmojiSection>, keep: (EmojiEntry) -> Boolean = { true }): List<EmojiSection> {
        val freq = EmojiRecentCache.frequentOrder(frequent).map { EmojiEntry(it.unicode, it.label) }.filter(keep)
        return (if (freq.isEmpty()) emptyList() else listOf(EmojiSection(EmojiSectionId.frequent, freq))) + categories
    }

    /** Name search across every category, each emoji once. */
    fun search(query: String, categories: List<EmojiSection>): List<EmojiEntry> {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return emptyList()
        return categories.asSequence().flatMap { it.entries.asSequence() }.filter { q in it.name.lowercase() }
            .distinctBy { it.emoji }.toList()
    }
}
