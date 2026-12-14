package com.example.chat.ui.kit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the scales that replace the drift the audit measured: 37 font sizes, 32 radii, 9,722 dp
 * values with 36.9% off the grid. A scale that can be edited freely is not a scale, so these
 * assertions are the contract rather than the current state.
 */
class ChatyTokenScaleTest {

    @Test
    fun theTypeScaleHasSevenRolesAndNothingBelowTheInformationFloor() {
        assertEquals(7, ChatyTypeRole.entries.size)
        for (role in ChatyTypeRole.entries) {
            assertTrue(
                "${role.name} is ${role.sizeSp} sp, below the ${ChatyTypeRole.INFORMATION_FLOOR_SP} sp floor",
                role.sizeSp >= ChatyTypeRole.INFORMATION_FLOOR_SP,
            )
            assertTrue("${role.name} needs a line height, not an inherited one", role.lineHeightSp > role.sizeSp)
        }
    }

    @Test
    fun theTypeScaleRanksFromDisplayDownToCaption() {
        val sizes = ChatyTypeRole.entries.map { it.sizeSp }
        assertEquals(sizes.sortedDescending(), sizes)
        assertTrue("body must be the largest of the reading sizes",
            ChatyTypeRole.body.sizeSp > ChatyTypeRole.bodySmall.sizeSp)
    }

    @Test
    fun theTypeScaleClampsLikeTheGeometryDoes() {
        assertEquals(ChatyTypeRole.body.sizeSp * ChatyTypeRole.MAX_SCALE,
            ChatyTypeRole.body.scaledSize(4f), 0.001f)
        assertEquals(ChatyTypeRole.body.sizeSp * ChatyTypeRole.MIN_SCALE,
            ChatyTypeRole.body.scaledSize(0.2f), 0.001f)
        assertEquals(ChatyTypeRole.body.sizeSp, ChatyTypeRole.body.scaledSize(1f), 0.001f)
    }

    @Test
    fun spacingIsOneFourDpRhythmWithOneHairline() {
        val steps = ChatySpacing.steps
        assertEquals(steps.sorted(), steps)
        assertEquals(ChatySpacing.hairline, steps.first())
        for (step in steps.drop(1)) {
            assertEquals("$step dp is not on the 4 dp rhythm", 0, step % 4)
        }
        assertEquals(12, steps.size)
    }

    @Test
    fun thereAreFourRadiiAndTheContainerIsTheOwnersTen() {
        assertEquals(4, listOf(ChatyRadius.small, ChatyRadius.container, ChatyRadius.card, ChatyRadius.full).size)
        assertEquals(10, ChatyRadius.containerDp)
        assertEquals(listOf(6, 10, 16), ChatyRadius.allDp)
    }

    @Test
    fun elevationRisesMonotonically() {
        val levels = ChatyElevation.entries.map { it.dp }
        assertEquals(levels.sorted(), levels)
        assertEquals(0, ChatyElevation.flat.dp)
        assertEquals(4, levels.size)
    }

    @Test
    fun theStateMatrixNamesEveryState() {
        assertEquals(
            listOf("default", "pressed", "focused", "selected", "disabled", "loading", "error", "empty"),
            ChatyComponentState.states,
        )
        assertTrue("a pressed scale above 1 would read as a bounce, not a press",
            ChatyComponentState.PRESSED_SCALE < 1f)
        assertTrue("an icon press should be stronger than a control press",
            ChatyComponentState.PRESSED_ICON_SCALE < ChatyComponentState.PRESSED_SCALE)
        assertTrue("focus and disabled must both clear 3:1",
            ChatyComponentState.FOCUS_RING_TARGET >= 3f && ChatyComponentState.DISABLED_TARGET >= 3f)
    }
}
