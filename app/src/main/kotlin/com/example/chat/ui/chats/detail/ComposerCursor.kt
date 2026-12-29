package com.example.chat.ui.chats.detail

/** Result of an edit made from outside the message box (the emoji panel): new text and where the cursor goes. */
data class ComposerEdit(val text: String, val cursor: Int)

/** Pure text edits the emoji panel makes in the message box, at the cursor, like a keyboard does. */
object ComposerEditing {
    /** Puts [insert] in place of the selection (or at the cursor) and moves the cursor after it. */
    fun insert(text: String, selectionStart: Int, selectionEnd: Int, insert: String): ComposerEdit {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        return ComposerEdit(text.substring(0, start) + insert + text.substring(end), start + insert.length)
    }

    /** Deletes the selection, or the one character before the cursor, keeping a whole emoji (joined emoji, skin
     *  tones and flags too) together. Null when there is nothing before the cursor. */
    fun backspace(text: String, selectionStart: Int, selectionEnd: Int): ComposerEdit? {
        val start = minOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        val end = maxOf(selectionStart, selectionEnd).coerceIn(0, text.length)
        if (start != end) return ComposerEdit(text.substring(0, start) + text.substring(end), start)
        if (start == 0) return null
        val it = java.text.BreakIterator.getCharacterInstance()
        it.setText(text)
        val from = it.preceding(start).let { p -> if (p == java.text.BreakIterator.DONE) 0 else p }
        return ComposerEdit(text.substring(0, from) + text.substring(start), from)
    }
}

/** Where the cursor is in the message box, shared between the box and the emoji panel. The box writes it on every
 *  change; the panel inserts at it while the keyboard is down. Plain fields: nothing needs to redraw on a move. */
class ComposerSelectionState {
    @Volatile var text: String? = null
        internal set
    @Volatile var start: Int = -1
        internal set
    @Volatile var end: Int = -1
        internal set
    @Volatile private var expected: ComposerEdit? = null

    internal fun update(text: String, start: Int, end: Int) {
        this.text = text
        this.start = start
        this.end = end
        if (expected?.text == text) expected = null
    }

    /** Selection for [current]; the end of the text when the box has not reported one for this text. */
    fun selectionFor(current: String): Pair<Int, Int> =
        if (text == current && start in 0..current.length && end in 0..current.length) start to end
        else current.length to current.length

    /** The panel is about to set [edit]'s text; the box then puts its cursor at [ComposerEdit.cursor]. */
    fun expect(edit: ComposerEdit) {
        expected = edit
        // Quick taps can land before the box redraws, so the next one already uses the new cursor.
        text = edit.text
        start = edit.cursor
        end = edit.cursor
    }

    internal fun cursorFor(newText: String): Int? = expected?.takeIf { it.text == newText }?.cursor
}

val LocalComposerSelection = androidx.compose.runtime.staticCompositionLocalOf<ComposerSelectionState?> { null }
