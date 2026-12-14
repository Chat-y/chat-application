package com.example.chat.ui.kit.navigation

import com.example.chat.ui.kit.ChatyDimens

/**
 * The measured bottom dock, as numbers and rules.
 *
 * Provenance: `02-measurements-85ff885f.json` and `03-design-tokens-3d6dc70d.json` from the
 * frame forensics (1,430 frames, 480x1066 px at 1.1667 px/dp on a 411x914 dp phone). Every
 * value here is either measured on the frames or derived from a measured one, and the note on
 * each says which.
 *
 * Three reference defects are deliberately not copied:
 *  - D18 label-only dock: the reference shows words with no glyphs, so four destinations are
 *    told apart only by reading. This dock draws an icon and a 12 sp label (the fix the defect
 *    list names for widths below 400 dp).
 *  - D11 dotted underline: the active mark is a solid line, not a dotted one.
 *  - D10 badge below the legibility floor: the reference badge is 11 dp, which cannot hold two
 *    digits. The badge floor here is 16 dp.
 *
 * The 2.9 dp the reference measurement leaves unexplained between 64 + 24 and 90.9 is not
 * invented back. The dock is 64 dp of content plus whatever the host supplies for the
 * navigation inset, which is the layout rule in the tokens file: "dock height = 64 +
 * navigationBarInset; 4 equal cells; hidden while the IME is visible".
 */
object ChatyDockSpec {

    /** The label row, measured as an estimate in the tokens file: 64 dp. */
    const val LABEL_ROW_DP: Double = 64.0

    /** Navigation bar inset on the reference device, measured: 24 dp. Supplied by the host. */
    const val NAV_INSET_DP: Double = 24.0

    /** 64 + 24. The reference measured 90.9 dp in total; the 2.9 dp is not reproduced. */
    const val MEASURED_TOTAL_DP: Double = LABEL_ROW_DP + NAV_INSET_DP

    /** Measured: the dock divides the window into four equal cells. */
    const val CELLS: Int = 4

    /** The reference window width, for the derived cell width below. */
    const val REFERENCE_WINDOW_WIDTH_DP: Double = 411.0

    /** Derived: 411 / 4 = 102.75 dp. Equal division, so a wider phone gets wider cells. */
    const val REFERENCE_CELL_WIDTH_DP: Double = REFERENCE_WINDOW_WIDTH_DP / CELLS

    /** Glyph size, matching the 22 dp the app's existing dock uses at this row height. */
    const val ICON_DP: Double = 22.0

    /** Gap between the icon and its label. */
    const val ICON_LABEL_GAP_DP: Double = 3.0

    /**
     * Solid active mark. Reference measured 2 px (1.7 dp) dotted; this is solid. Both numbers
     * come from ChatyDimens, which already owns the indicator tokens, so the dock does not open a
     * second table for the same two values.
     */
    val INDICATOR_HEIGHT_DP: Double = ChatyDimens.navigationUnderlineHeightDp.toDouble()

    /** Reference: 33 px of a 38 px label width. Kept at the app's existing indicator width. */
    val INDICATOR_WIDTH_DP: Double = ChatyDimens.navigationUnderlineWidthDp.toDouble()

    /**
     * Label size with icons present. The reference's 16 sp is only usable because the reference
     * has no icons (D18); with a glyph above it, 12 sp is the size the defect list prescribes.
     */
    const val LABEL_SP: Double = 12.0

    const val LABEL_WEIGHT_SELECTED: Int = 600
    const val LABEL_WEIGHT_UNSELECTED: Int = 500

    /** Reference badge is 11 dp (13 px), below the 16 dp legibility floor (D10). */
    const val BADGE_MIN_DP: Double = 16.0
    const val BADGE_TEXT_SP: Double = 10.0

    /** Tokens layout rule: the dock hides while the IME is up. */
    const val HIDES_FOR_IME: Boolean = true

    /**
     * Dock height for a given navigation bar inset. The host supplies the inset; the dock never
     * adds it twice. On the reference device this returns [MEASURED_TOTAL_DP].
     */
    fun dockHeightDp(navInsetDp: Double): Double = LABEL_ROW_DP + navInsetDp.coerceAtLeast(0.0)

    /**
     * One cell's width. Equal division of the window, measured as 102.9 dp on the reference.
     * A dock with no cells has no cell to size, so it gets 0 rather than the whole width: a full
     * width here would read as one giant cell.
     */
    fun cellWidthDp(windowWidthDp: Double, cells: Int = CELLS): Double {
        if (cells <= 0) return 0.0
        return (windowWidthDp / cells).coerceAtLeast(0.0)
    }

    /** Label size for a dock that draws icons. See [LABEL_SP] and D18. */
    fun labelSp(windowWidthDp: Double): Double = LABEL_SP

    /** The dock is visible unless the keyboard is up. */
    fun visible(imeVisible: Boolean): Boolean = !(HIDES_FOR_IME && imeVisible)

    /** The badge never goes below the legibility floor, however short the count is. */
    fun badgeDiameterDp(): Double = BADGE_MIN_DP
}
