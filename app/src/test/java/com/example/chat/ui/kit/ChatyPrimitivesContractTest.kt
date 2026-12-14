package com.example.chat.ui.kit

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Source contract for the UI-system primitives. Not a UI test: it guards two things a compiler
 * cannot, and that a reviewer cannot reliably check by eye across twenty files.
 *
 * First, the no-Material rule. Every primitive must be free of `androidx.compose.material3`, so
 * the chat path can migrate onto it without carrying a Material surface along.
 *
 * Second, the reuse rule. A primitive that needs the header collapse math must call the existing
 * tested function rather than re-derive it, and the one text primitive must be built on
 * foundation's BasicText rather than a Material text.
 */
class ChatyPrimitivesContractTest {

    private fun source(relative: String): String {
        var dir: File? = File(System.getProperty("user.dir")).absoluteFile
        while (dir != null) {
            val root = File(dir, "app/src/main/kotlin/com/example/chat/$relative")
            val app = File(dir, "src/main/kotlin/com/example/chat/$relative")
            val candidate = if (root.isFile) root else app
            if (candidate.isFile) {
                return candidate.readText()
                    .replace(Regex("/\\*.*?\\*/", RegexOption.DOT_MATCHES_ALL), "")
                    .lineSequence().filterNot { it.trimStart().startsWith("//") }.joinToString("\n")
            }
            dir = dir.parentFile
        }
        error("Repository source not found: $relative")
    }

    private val primitives = listOf(
        "ui/kit/ChatyText.kt",
        "ui/kit/ChatyIconButton.kt",
        "ui/kit/ChatyFilterChip.kt",
        "ui/kit/ChatyScaffold.kt",
        "ui/kit/ChatySheet.kt",
        "ui/kit/ChatyAvatar.kt",
        "ui/kit/ChatyUnreadBadge.kt",
        "ui/kit/ChatyTimestampLabel.kt",
        "ui/kit/ChatyPreviewText.kt",
        "ui/kit/ChatySearchField.kt",
        "ui/kit/ChatyEmptyState.kt",
        "ui/kit/navigation/ChatyToolbar.kt",
        "ui/kit/navigation/ChatyExpandableHeader.kt",
        "ui/kit/navigation/ChatyHeaderSpec.kt",
        "ui/kit/navigation/ChatyBottomNavigation.kt",
        "ui/kit/navigation/ChatyDockSpec.kt",
        "ui/kit/navigation/ChatyPageContainer.kt",
        "ui/kit/navigation/ChatyFloatingAction.kt",
        "ui/settings/ChatySettingsGroup.kt",
        "ui/settings/ChatySettingsRow.kt",
        "ui/settings/ChatyAnimatedSwitch.kt",
        "ui/settings/theme/ChatyColorPicker.kt",
        "ui/settings/theme/ChatyThemeDialog.kt",
    )

    @Test fun everyPrimitiveExistsAndCarriesNoMaterialSurface() {
        for (path in primitives) {
            val text = source(path)
            assertTrue("$path is empty", text.isNotBlank())
            assertFalse("$path imports a Material3 surface", text.contains("androidx.compose.material3"))
            assertFalse("$path imports Material icons", text.contains("androidx.compose.material.icons"))
        }
    }

    /**
     * The dock's three corrections must stay corrections. A label-only dock, a dotted active
     * mark and a badge under the legibility floor are the reference's defects, not its design.
     */
    @Test fun theDockKeepsItsMeasuredGeometryAndItsThreeCorrections() {
        val spec = source("ui/kit/navigation/ChatyDockSpec.kt")
        assertTrue(spec.contains("LABEL_ROW_DP: Double = 64.0"))
        assertTrue(spec.contains("NAV_INSET_DP: Double = 24.0"))
        assertTrue(spec.contains("CELLS: Int = 4"))
        assertTrue(spec.contains("LABEL_SP: Double = 12.0"))
        assertTrue(spec.contains("BADGE_MIN_DP: Double = 16.0"))
        val dock = source("ui/kit/navigation/ChatyBottomNavigation.kt")
        // Every number the dock draws comes from the spec, not from a second table.
        assertTrue(dock.contains("ChatyDockSpec."))
        assertTrue(dock.contains("ChatyIcon("))
    }

    @Test fun theTextPrimitiveIsFoundationBasicText() {
        val text = source("ui/kit/ChatyText.kt")
        assertTrue(text.contains("androidx.compose.foundation.text.BasicText"))
        assertTrue(text.contains("BasicText("))
        // Colour must come from the theme resolver, never a literal palette.
        assertTrue(text.contains("LocalAppColors.current"))
        assertTrue(text.contains("chatyTextColor"))
    }

    /**
     * The header collapse must stay scroll-linked. The first draft of ChatyExpandableHeader
     * tweened the height, which is the exact bug the frame forensics name, so this guards both
     * the reuse of the tested clamp and the absence of an independent animation on the height.
     */
    @Test fun theHeaderReusesTheTestedScrollMathAndNeverAnimatesItsHeight() {
        val spec = source("ui/kit/navigation/ChatyHeaderSpec.kt")
        assertTrue(spec.contains("referenceHeaderScrollOffset("))
        // The fraction is a function of the scroll, not a stored or animated value.
        assertTrue(spec.contains("fun collapseFraction("))

        val header = source("ui/kit/navigation/ChatyExpandableHeader.kt")
        assertFalse("the header animates its collapse", header.contains("animateFloatAsState"))
        assertFalse("the header tweens its collapse", header.contains("tween("))
        assertTrue(header.contains("ChatyHeaderSpec.identityAlpha"))
        assertTrue(header.contains("ChatyHeaderSpec.titleAlpha"))
    }

    @Test fun theDockResolvesSelectionByIdNotPosition() {
        val text = source("ui/kit/navigation/ChatyBottomNavigation.kt")
        assertTrue(text.contains("val id: String"))
        assertTrue(text.contains("selectedId: String?"))
        assertTrue(text.contains("item.id == selectedId"))
    }

    @Test fun thePageContainerAlwaysScopesSavedState() {
        val text = source("ui/kit/navigation/ChatyPageContainer.kt")
        assertTrue(text.contains("SaveableStateProvider(pageKey)"))
    }

    @Test fun theSwitchHasExactlyOneToggleOwner() {
        val text = source("ui/settings/ChatyAnimatedSwitch.kt")
        assertTrue(text.contains("toggleable("))
        // A non-interactive switch must be silent to assistive tech, or the row repeats it.
        assertTrue(text.contains("clearAndSetSemantics"))
    }

    @Test fun theMotionPrimitiveHonoursReducedMotion() {
        val icon = source("ui/kit/ChatyIconButton.kt")
        val chip = source("ui/kit/ChatyFilterChip.kt")
        val fab = source("ui/kit/navigation/ChatyFloatingAction.kt")
        assertTrue(icon.contains("motionDurationMs("))
        assertTrue(chip.contains("motionDurationMs("))
        assertTrue(fab.contains("motionDurationMs("))
    }

    @Test fun theColourPickerReusesTheExistingLogic() {
        val text = source("ui/settings/theme/ChatyColorPicker.kt")
        assertTrue(text.contains("ColorPickerLogic.presetSwatches"))
        assertTrue(text.contains("ColorPickerLogic.fromHex"))
        assertTrue(text.contains("ColorPickerLogic.hasContrastWarning"))
    }
}
