package com.example.chat.ui.island

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.chat.island.core.IslandSettings
import com.example.chat.island.core.Trigger
import com.example.chat.island.engine.IslandController
import com.example.chat.island.engine.IslandOverlay
import com.example.chat.island.engine.IslandPhase
import com.example.chat.island.engine.LiveIsland

/**
 * Draws the island inside Chaty when it is on but Android has not started the window above other
 * apps. The two never show together: this one stays empty while the other window is there.
 */
@Composable
fun DynamicIslandOverlayHost(
    @Suppress("UNUSED_PARAMETER") controller: DynamicIslandController,
    anchorInput: CutoutAnchorInput,
    @Suppress("UNUSED_PARAMETER") screenHeight: Double,
    content: @Composable () -> Unit = {},
) {
    val windowed by IslandOverlay.hosting.collectAsState()
    val enabled by IslandSettings.enabled.collectAsState()
    val state by IslandController.state.collectAsState()
    Box(Modifier.fillMaxSize()) {
        content()
        if (windowed || !enabled) return@Box
        if (state.phase == IslandPhase.Expanded) {
            Box(Modifier.fillMaxSize().clickable(remember { MutableInteractionSource() }, indication = null) { IslandController.close() })
        }
        val anchor = CutoutAnchorResolver.resolve(anchorInput)
        val density = LocalDensity.current
        val cameraBottom = anchorInput.cutoutBounds.firstOrNull { it[1] <= 0.0 }?.get(3) ?: 0.0
        LiveIsland(
            Modifier.padding(top = anchor.topOffset.dp),
            cameraDepth = { with(density) { (cameraBottom - anchor.topOffset).coerceAtLeast(0.0).dp.toPx() } },
        )
    }
}

/** True while a minimised Chaty call is on the island. Otherwise the in-app call bar has to show it. */
@Composable
fun rememberIslandShowsCalls(): Boolean {
    val enabled by IslandSettings.enabled.collectAsState()
    val triggers by IslandSettings.triggers.collectAsState()
    return enabled && Trigger.Calls.key in triggers
}
