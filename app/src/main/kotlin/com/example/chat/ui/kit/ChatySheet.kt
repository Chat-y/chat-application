package com.example.chat.ui.kit

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.chat.ui.theme.LocalAppColors

/**
 * The one bottom sheet for the Chaty UI system.
 *
 * The chat path opens Material's ModalBottomSheet in eight places. This keeps the contract those
 * call sites already rely on (a dismiss request, a container colour, the shared grabber, a
 * maximum height, content in a Column) and drops the Material chrome: no tonal elevation, no
 * Material drag handle, no Material shape, no Material scrim colour.
 *
 * The radius is the modal token, applied to the top corners only, which is what a sheet pinned to
 * the bottom edge needs. The scrim is the theme shadow at a fixed alpha so it reads the same in
 * light and dark. Content scrolls only if the caller scrolls it: a sheet that scrolls its own
 * content fights a list inside it.
 */
@Composable
fun ChatySheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    containerColor: Color = LocalAppColors.current.surfaceElevated,
    showGrabber: Boolean = true,
    dismissOnScrimTap: Boolean = true,
    maxHeightFraction: Float = 0.8f,
    content: @Composable ColumnScope.() -> Unit,
) {
    val colors = LocalAppColors.current
    val sheetShape = RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp)
    val scrimInteraction = remember { MutableInteractionSource() }
    Dialog(
        onDismissRequest = onDismissRequest,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnClickOutside = dismissOnScrimTap,
        ),
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
            Box(
                Modifier
                    .fillMaxSize()
                    .background(colors.shadow)
                    .clickable(
                        interactionSource = scrimInteraction,
                        indication = null,
                        enabled = dismissOnScrimTap,
                        onClick = onDismissRequest,
                    ),
            )
            Box(
                modifier = modifier
                    .fillMaxWidth()
                    .fillMaxHeight(maxHeightFraction.coerceIn(0.2f, 1f))
                    .clip(sheetShape)
                    .background(containerColor)
                    .navigationBarsPadding(),
            ) {
                Column(Modifier.fillMaxWidth()) {
                    if (showGrabber) ChatySheetGrabber()
                    Column(Modifier.fillMaxWidth(), content = content)
                }
            }
        }
    }
}
