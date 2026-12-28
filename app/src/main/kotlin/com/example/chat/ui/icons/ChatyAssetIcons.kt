package com.example.chat.ui.icons

import androidx.annotation.DrawableRes

/**
 * Finds the drawing for an icon in a pack.
 *
 * Camera effect icons are shared by every pack. If a pack has no drawing for an icon, the Chaty Original drawing is
 * used, never one from another pack; [missing] lists those icons.
 */
object ChatyAssetIcons {
    private fun pack(theme: ChatyIconThemeId): ChatyPackGlyphs = when (theme) {
        ChatyIconThemeId.original -> OriginalGlyphs.pack
        ChatyIconThemeId.roundedSolid -> RoundedSolidGlyphs.pack
        ChatyIconThemeId.cleanOutline -> CleanOutlineGlyphs.pack
        ChatyIconThemeId.airyLine -> AiryLineGlyphs.pack
        ChatyIconThemeId.evenOutline -> EvenOutlineGlyphs.pack
        ChatyIconThemeId.fineLine -> FineLineGlyphs.pack
        ChatyIconThemeId.materialExpressive -> MaterialExpressiveGlyphs.pack
        ChatyIconThemeId.cupertino -> CupertinoGlyphs.pack
        ChatyIconThemeId.liquidGlass -> LiquidGlassGlyphs.pack
        ChatyIconThemeId.boldRound -> BoldRoundGlyphs.pack
    }

    /** Icons that change to a filled drawing when their tab is open. */
    val selectableIcons: Set<ChatyIconId> get() = OriginalGlyphs.pack.selected.keys

    @DrawableRes
    fun drawable(theme: ChatyIconThemeId, icon: ChatyIconId, selected: Boolean = false): Int {
        val glyphs = pack(theme)
        return (if (selected) glyphs.selected[icon] else null)
            ?: glyphs.glyphs[icon]
            ?: ChatyCameraPurposeArtwork.drawables[icon]
            ?: OriginalGlyphs.pack.glyphs.getValue(icon)
    }

    /** Icons this pack borrows from Chaty Original. */
    fun missing(theme: ChatyIconThemeId): List<ChatyIconId> =
        (OriginalGlyphs.pack.glyphs.keys - pack(theme).glyphs.keys).toList()
}
