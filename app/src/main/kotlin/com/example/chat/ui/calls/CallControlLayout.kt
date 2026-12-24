package com.example.chat.ui.calls

import com.example.chat.ui.calls.bundles.CallBundleId

/** 88dp labelled pills separated by 12dp; small windows stack rather than overlap. */
internal fun googleLatestCallControlColumns(availableWidthDp: Int): Int =
    ((availableWidthDp + 12) / 100).coerceIn(1, 3)

/** How a design arranges the shared controls. */
internal data class BundleControlLayout(
    val columns: Int, val circle: Boolean, val panel: Boolean,
    val panelRadiusDp: Int, val controlRadiusDp: Int,
    val spacingDp: Int, val wideEnd: Boolean, val endFirst: Boolean = false,
)

internal fun bundleControlLayout(bundle: CallBundleId): BundleControlLayout = when (bundle) {
    CallBundleId.APPLE_IOS -> BundleControlLayout(3, true, false, 0, 36, 22, false)
    CallBundleId.CHATY_DEFAULT -> BundleControlLayout(3, true, false, 0, 39, 24, false)
    CallBundleId.SAMSUNG_ONE_UI -> BundleControlLayout(3, true, true, 28, 28, 14, false)
    CallBundleId.GOOGLE_PHONE_LATEST -> BundleControlLayout(3, false, true, 36, 32, 14, true)
    CallBundleId.GOOGLE_PHONE_CLASSIC -> BundleControlLayout(3, true, false, 0, 28, 20, false)
    CallBundleId.VIVO_IQOO -> BundleControlLayout(2, false, false, 24, 24, 12, true)
    CallBundleId.AZURE_RING_VERTICAL -> BundleControlLayout(3, true, false, 0, 28, 18, false)
    CallBundleId.MONO_CHEVRON_DARK -> BundleControlLayout(1, false, false, 0, 8, 12, true)
    CallBundleId.NEXTCLOUD_TALK -> BundleControlLayout(3, true, true, 16, 26, 12, false, true)
    CallBundleId.LIQUID_GLASS -> BundleControlLayout(3, true, true, 36, 32, 18, true)
}

/** Portrait and name sizes per design. A zero portrait means the backdrop carries the person. */
internal data class VoiceBundleIdentity(
    val avatarDp: Int, val nameSp: Int, val upperIdentity: Boolean, val lightName: Boolean = false,
)

internal fun voiceBundleIdentity(bundle: CallBundleId?): VoiceBundleIdentity = when (bundle) {
    CallBundleId.APPLE_IOS, null -> VoiceBundleIdentity(156, 32, true)
    CallBundleId.CHATY_DEFAULT -> VoiceBundleIdentity(0, 46, true)
    CallBundleId.SAMSUNG_ONE_UI -> VoiceBundleIdentity(104, 30, true)
    CallBundleId.GOOGLE_PHONE_LATEST -> VoiceBundleIdentity(176, 36, true)
    CallBundleId.GOOGLE_PHONE_CLASSIC -> VoiceBundleIdentity(120, 28, true)
    CallBundleId.VIVO_IQOO -> VoiceBundleIdentity(164, 34, true)
    CallBundleId.AZURE_RING_VERTICAL -> VoiceBundleIdentity(124, 34, true, true)
    CallBundleId.MONO_CHEVRON_DARK -> VoiceBundleIdentity(56, 44, true, true)
    CallBundleId.NEXTCLOUD_TALK -> VoiceBundleIdentity(148, 22, false)
    CallBundleId.LIQUID_GLASS -> VoiceBundleIdentity(132, 36, true)
}

/** Cells of at least [minCell] dp, so a label never pushes its neighbour into another row. */
internal fun responsiveAudioControlColumns(widthDp: Int, preferred: Int, minCell: Int = 76): Int =
    minOf(preferred, (widthDp / minCell).coerceAtLeast(1))

/** Columns for [count] controls: one row if it fits, else equal rows, else anything but a lone leftover. */
internal fun callGridColumns(count: Int, preferred: Int, widthDp: Int, minCell: Int = 76): Int {
    val most = minOf(responsiveAudioControlColumns(widthDp, preferred, minCell), count.coerceAtLeast(1))
    if (count <= most) return most
    val choices = most downTo 2
    return choices.firstOrNull { count % it == 0 } ?: choices.firstOrNull { count % it != 1 } ?: most
}
