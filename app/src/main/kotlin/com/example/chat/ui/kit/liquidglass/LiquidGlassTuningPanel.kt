package com.example.chat.ui.kit.liquidglass

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.chat.ui.theme.LocalAppColors

/**
 * Developer-only live tuning for the master Liquid Glass tokens. Every slider changes [LiquidGlassDefaults.live],
 * which every glass surface reads, so the whole app updates while you drag. Nothing here is saved; Reset puts the
 * defaults back. Copy token JSON copies the current values so they can be written into LiquidGlassTokens.
 */
@Composable
fun LiquidGlassTuningPanel(onCopied: (String) -> Unit = {}) {
    val colors = LocalAppColors.current
    val t = LiquidGlassDefaults.live
    fun set(change: LiquidGlassTokens.() -> LiquidGlassTokens) { LiquidGlassDefaults.live = t.change() }
    Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Knob("Refraction", t.refractionStrength, 0f..2.5f) { v -> set { copy(refractionStrength = v) } }
        Knob("Meniscus width", t.meniscusWidthDp, 4f..36f) { v -> set { copy(meniscusWidthDp = v) } }
        Knob("Dispersion", t.dispersionAmount, 0f..0.2f) { v -> set { copy(dispersionAmount = v) } }
        Knob("Blur", t.blurScale, 0f..2.5f) { v -> set { copy(blurScale = v) } }
        Knob("Light angle", t.lightAngleDeg, 0f..360f) { v -> set { copy(lightAngleDeg = v) } }
        Knob("Tint", t.tintStrength, 0.2f..2f) { v -> set { copy(tintStrength = v) } }
        Knob("Specular", t.specularOpacity, 0f..2f) { v -> set { copy(specularOpacity = v) } }
        Knob("Shadow depth", t.shadowDepth, 0f..2.5f) { v -> set { copy(shadowDepth = v) } }
        Knob("Motion speed", t.motionSpeed, 0.25f..2.5f) { v -> set { copy(motionSpeed = v) } }
        val context = LocalContext.current
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp)) {
            com.example.chat.ui.kit.ChatyChoiceTile("Copy token JSON", {
                val clip = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                clip.setPrimaryClip(android.content.ClipData.newPlainText("Liquid Glass tokens", t.toJson()))
                onCopied("Liquid Glass tokens copied")
            }, Modifier.weight(1f))
            com.example.chat.ui.kit.ChatyChoiceTile("Reset", { LiquidGlassDefaults.live = LiquidGlassDefaults.tokens }, Modifier.weight(1f))
        }
        Spacer(Modifier.width(1.dp))
        Text("Changes last until Chaty restarts.", color = colors.foregroundSecondary, fontSize = 12.sp, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun Knob(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    val colors = LocalAppColors.current
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = colors.foreground, fontSize = 14.sp, modifier = Modifier.weight(1f))
        Text("%.2f".format(value), color = colors.foregroundSecondary, fontSize = 12.sp)
    }
    Slider(value = value, onValueChange = onChange, valueRange = range)
}
