package com.example.chat.ui.kit.navigation

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The dock's measured numbers and its three corrections, as pure arithmetic.
 *
 * Source: the frame forensics. Anything here that disagrees with
 * 03-design-tokens-3d6dc70d.json is a bug in the spec, not a preference.
 */
class ChatyDockSpecTest {

    @Test
    fun theDockIsTheLabelRowPlusTheNavigationInset() {
        assertEquals(64.0, ChatyDockSpec.LABEL_ROW_DP, 0.0)
        assertEquals(24.0, ChatyDockSpec.NAV_INSET_DP, 0.0)
        assertEquals(88.0, ChatyDockSpec.dockHeightDp(ChatyDockSpec.NAV_INSET_DP), 0.0)
        assertEquals(88.0, ChatyDockSpec.MEASURED_TOTAL_DP, 0.0)
    }

    @Test
    fun aHostWithNoNavigationInsetGetsTheLabelRowOnly() {
        assertEquals(64.0, ChatyDockSpec.dockHeightDp(0.0), 0.0)
        assertEquals(64.0, ChatyDockSpec.dockHeightDp(-12.0), 0.0)
    }

    @Test
    fun theReferenceWindowDividesIntoFourEqualCells() {
        assertEquals(4, ChatyDockSpec.CELLS)
        assertEquals(102.75, ChatyDockSpec.REFERENCE_CELL_WIDTH_DP, 0.001)
        assertEquals(102.75, ChatyDockSpec.cellWidthDp(411.0), 0.001)
    }

    @Test
    fun aWiderWindowGetsWiderCellsAndNeverAFifthColumn() {
        assertTrue(ChatyDockSpec.cellWidthDp(600.0) > ChatyDockSpec.REFERENCE_CELL_WIDTH_DP)
        assertEquals(150.0, ChatyDockSpec.cellWidthDp(600.0), 0.0)
        assertEquals(0.0, ChatyDockSpec.cellWidthDp(400.0, 0), 0.0)
    }

    @Test
    fun theLabelIsTheSizeTheDefectListPrescribesForAnIconDock() {
        // D18: the reference is label-only at 16 sp, which is why it reads as four words with
        // nothing to recognise. With glyphs, 12 sp.
        assertEquals(12.0, ChatyDockSpec.LABEL_SP, 0.0)
        assertEquals(12.0, ChatyDockSpec.labelSp(411.0), 0.0)
        assertEquals(12.0, ChatyDockSpec.labelSp(320.0), 0.0)
    }

    @Test
    fun theActiveMarkIsSolidAndNotTheDottedReference() {
        assertEquals(3.0, ChatyDockSpec.INDICATOR_HEIGHT_DP, 0.0)
        assertEquals(24.0, ChatyDockSpec.INDICATOR_WIDTH_DP, 0.0)
        assertTrue(ChatyDockSpec.INDICATOR_HEIGHT_DP > 0.0)
    }

    @Test
    fun theBadgeNeverDropsBelowTheLegibilityFloor() {
        // D10: the reference badge is 11 dp and clips two digits.
        assertTrue(ChatyDockSpec.badgeDiameterDp() >= 16.0)
        assertEquals(16.0, ChatyDockSpec.badgeDiameterDp(), 0.0)
        assertTrue(ChatyDockSpec.BADGE_TEXT_SP <= 11.0)
    }

    @Test
    fun theCellFitsGlyphGapAndLabelInsideTheLabelRow() {
        val used = ChatyDockSpec.INDICATOR_HEIGHT_DP + 4.0 +
            ChatyDockSpec.ICON_DP + ChatyDockSpec.ICON_LABEL_GAP_DP +
            ChatyDockSpec.LABEL_SP * 1.35
        assertTrue("dock content $used must fit ${ChatyDockSpec.LABEL_ROW_DP}", used <= ChatyDockSpec.LABEL_ROW_DP)
    }

    @Test
    fun theDockHidesWhileTheKeyboardIsUp() {
        assertTrue(ChatyDockSpec.HIDES_FOR_IME)
        assertFalse(ChatyDockSpec.visible(imeVisible = true))
        assertTrue(ChatyDockSpec.visible(imeVisible = false))
    }
}
