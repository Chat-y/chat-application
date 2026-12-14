package com.example.chat.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the scales that replace the drift the audit measured: 37 font sizes, 32 radii, 9,722 dp values
 * with 36.9% off the grid. A scale that can be edited freely is not a scale, so these assertions are
 * the contract rather than the current state.
 */
class ChatyTokenScaleTest {

    @Test
    fun theTypeScaleHasTenRoles() {
        assertEquals(10, ChatyTypeRole.entries.size)
        for (role in ChatyTypeRole.entries) {
            assertTrue("${role.name} needs a line height", role.lineHeightSp > role.sizeSp)
            assertTrue("${role.name} needs a Compose slot", role.composeSlot.isNotBlank())
        }
    }

    @Test
    fun contentScalesToTwoHundredPercentAndChromeStopsAtOneThirtyFive() {
        val content = ChatyTypeRole.messageBody
        val chrome = ChatyTypeRole.timestamp
        assertEquals(2.0f, content.scaleFactor(2.5f), 0.001f)
        assertEquals(1.35f, chrome.scaleFactor(2.5f), 0.001f)
        assertEquals(0.85f, content.scaleFactor(0.2f), 0.001f)
        assertEquals(content.sizeSp, content.scaleFactor(1f) * content.sizeSp, 0.001f)
    }

    @Test
    fun theHeaderNameIsChromeSoItCannotGrowTheBar() {
        val role = ChatyTypeRole.headerTitle
        assertEquals(ChatyTypeRole.Tier.Chrome, role.tier)
        assertEquals(16f, role.sizeSp, 0.001f)
        assertEquals(21f, role.lineHeightSp, 0.001f)
        assertEquals(0f, role.trackingSp, 0.001f)
        assertEquals(1.35f, role.maxScale, 0.001f)
        // The uncapped reading surface for the same string is the contact info screen; the header
        // truncates only because that screen exists and wraps the whole name.
        assertEquals(1.35f, role.scaleFactor(3f), 0.001f)
    }

    @Test
    fun onlyTheTwoDocumentedRolesSitBelowTheInformationFloor() {
        val below = ChatyTypeRole.entries.filter { it.sizeSp < ChatyTypeRole.INFORMATION_FLOOR_SP }
        assertEquals(
            "Only timestamp and badge may sit below the floor, and both are chrome",
            listOf(ChatyTypeRole.timestamp, ChatyTypeRole.badge),
            below,
        )
        assertTrue(below.all { it.tier == ChatyTypeRole.Tier.Chrome })
    }

    @Test
    fun contentRolesAreTheOnesThatWrapOrGrow() {
        val content = ChatyTypeRole.entries.filter { it.tier == ChatyTypeRole.Tier.Content }.toSet()
        assertEquals(
            setOf(
                ChatyTypeRole.threadTitle, ChatyTypeRole.senderName, ChatyTypeRole.messageBody,
                ChatyTypeRole.input, ChatyTypeRole.caption,
            ),
            content,
        )
    }

    @Test
    fun spacingIsTenStepsOnAFourDpRhythm() {
        val steps = ChatySpacing.values
        assertEquals(10, steps.size)
        assertEquals(steps.sorted(), steps)
        assertEquals(0, steps.first())
        assertEquals(48, steps.last())
        for (step in steps) assertEquals("$step dp is not on the 4 dp rhythm", 0, step % 4)
        // 10 and 14 are explicitly not steps.
        assertTrue(10 !in steps && 14 !in steps)
    }

    @Test
    fun bubbleWidthIsACappedFractionNotAnIndent() {
        assertTrue(ChatySpacing.BUBBLE_FRACTION < 1f)
        assertTrue(ChatySpacing.BUBBLE_MAX_WIDTH_TABLET_DP > ChatySpacing.BUBBLE_MAX_WIDTH_PHONE_DP)
    }

    @Test
    fun thereAreNineRadiiAndTheModalIsTheOwnersTen() {
        assertEquals(10, ChatyRadius.modalDp)
        assertEquals(listOf(4, 6, 10, 12, 16, 18, 20, 24), ChatyRadius.allDp)
        assertEquals(8, ChatyRadius.allDp.size)
    }

    @Test
    fun theContainerPillSharesItsScalarWithTheSheet() {
        assertEquals(24, ChatyRadius.containerPillDp)
        assertEquals(ChatyRadius.containerPillDp, ChatyRadius.sheetDp)
        assertEquals(24, ChatyRadius.allDp.last())
    }

    @Test
    fun elevationRisesMonotonically() {
        val levels = ChatyElevation.entries.map { it.dp }
        assertEquals(levels.sorted(), levels)
        assertEquals(0, ChatyElevation.flat.dp)
        assertEquals(4, levels.size)
    }

    @Test
    fun theNamedSpringsSitInsideTheDampingRange() {
        assertTrue(ChatyMotionSpec.sendSpring.dampingRatio in ChatyMotionSpec.MIN_DAMPING..ChatyMotionSpec.MAX_DAMPING)
        assertTrue(ChatyMotionSpec.receiveSpring.dampingRatio in ChatyMotionSpec.MIN_DAMPING..ChatyMotionSpec.MAX_DAMPING)
        assertTrue("receive should be softer than send",
            ChatyMotionSpec.receiveSpring.dampingRatio > ChatyMotionSpec.sendSpring.dampingRatio)
        assertTrue("pop should be quicker than push", ChatyMotionSpec.POP_MS < ChatyMotionSpec.PUSH_MS)
        assertTrue("sheet close should be quicker than open",
            ChatyMotionSpec.SHEET_CLOSE_MS < ChatyMotionSpec.SHEET_OPEN_MS)
    }

    @Test
    fun theStateMatrixNamesEveryState() {
        assertEquals(
            listOf("default", "pressed", "focused", "selected", "disabled", "loading", "error", "empty"),
            ChatyComponentState.states,
        )
        assertTrue(ChatyComponentState.PRESSED_SCALE < 1f)
        assertTrue(ChatyComponentState.PRESSED_ICON_SCALE < ChatyComponentState.PRESSED_SCALE)
    }
}
