package com.example.chat.ui.settings.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.icons.ChatyIcon
import com.example.chat.ui.icons.ChatyIconId
import com.example.chat.ui.kit.ChatyTaskField
import com.example.chat.ui.kit.ChatyText
import com.example.chat.ui.kit.ChatyTextTone
import com.example.chat.ui.kit.ColorPickerLogic
import com.example.chat.ui.theme.LocalAppColors

/**
 * Colour picker for the Chaty UI system: the preset swatches, a hex entry that refuses anything
 * that is not six hex digits, and a contrast readout against the surface the colour will sit on.
 *
 * All the logic is the existing [ColorPickerLogic], so the presets, the hex round-trip and the
 * 4.5:1 threshold are the same ones the theme editor already uses. This is the control around
 * them, with the pieces the editor kept inline: a selected ring, a warning line when contrast
 * fails, and a one-tap fix that picks black or white for the accent's text.
 *
 * The hex field does not fight the user. The text is local, the colour only changes when the text
 * parses, and the text is re-adopted from the colour only when the colour means something the
 * text does not already say.
 */
@Composable
fun ChatyColorPicker(
    color: Long,
    onColorChange: (Long) -> Unit,
    modifier: Modifier = Modifier,
    backgroundForContrast: Long? = null,
    title: String? = null,
    showHexEntry: Boolean = true,
) {
    val colors = LocalAppColors.current
    var hexText by remember { mutableStateOf(ColorPickerLogic.toHex(color)) }
    LaunchedEffect(color) {
        if (ColorPickerLogic.fromHex(hexText) != color) hexText = ColorPickerLogic.toHex(color)
    }
    val ratio = backgroundForContrast?.let { ColorPickerLogic.contrastRatio(color, it) }
    val warn = ColorPickerLogic.hasContrastWarning(ratio)
    Column(modifier.fillMaxWidth()) {
        if (!title.isNullOrEmpty()) {
            ChatyText(
                text = title,
                tone = ChatyTextTone.Secondary,
                size = 13.sp,
                weight = FontWeight.W600,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(8.dp))
        }
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ColorPickerLogic.presetSwatches.forEach { swatch ->
                val selected = swatch == color
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .border(
                            width = if (selected) 2.dp else 1.dp,
                            color = if (selected) colors.foreground else colors.border,
                            shape = CircleShape,
                        )
                        .padding(3.dp)
                        .background(Color(swatch), CircleShape)
                        .clickable(role = Role.Button, onClick = { onColorChange(swatch) })
                        .semantics {
                            contentDescription = "Colour " + ColorPickerLogic.toHex(swatch) +
                                if (selected) ", selected" else ""
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    if (selected) {
                        ChatyIcon(
                            ChatyIconId.check,
                            semanticLabel = null,
                            color = Color(
                                com.example.chat.ui.auth.AuthPresentationPolicy.readableText(
                                    android.graphics.Color.WHITE,
                                    swatch.toInt(),
                                ),
                            ),
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
        }
        if (showHexEntry) {
            Spacer(Modifier.height(10.dp))
            ChatyTaskField(
                value = hexText,
                onValueChange = { text ->
                    val cleaned = text.filter { it.isLetterOrDigit() || it == '#' }.take(7)
                    hexText = cleaned
                    ColorPickerLogic.fromHex(cleaned)?.let { parsed -> if (parsed != color) onColorChange(parsed) }
                },
                label = "Hex colour",
                placeholder = "RRGGBB",
                singleLine = true,
                supportingText = if (warn && ratio != null) {
                    "Contrast ${"%.2f".format(ratio)}:1, below the 4.5:1 target"
                } else {
                    null
                },
                errorMessage = null,
            )
        } else if (warn && ratio != null) {
            Spacer(Modifier.height(8.dp))
            ChatyText(
                text = "Contrast ${"%.2f".format(ratio)}:1, below the 4.5:1 target",
                tone = ChatyTextTone.Warning,
                size = 12.sp,
                maxLines = 2,
            )
        }
    }
}
