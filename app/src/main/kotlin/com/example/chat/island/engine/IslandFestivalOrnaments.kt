package com.example.chat.island.engine

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/**
 * Festival decorations worn by the island pill itself (owner, 2026-12-25): a Santa cap on the top-right corner with
 * bells hanging from the pill for Christmas, a kite on a string for Sankranti, a lamp for Diwali, a crescent and lantern
 * for Eid and Ramadan, and a small sparkle for other days. [t] runs 0..1 in a slow loop so they sway gently. They stay
 * inside the island window's margin, so nothing is cut off.
 */
internal fun DrawScope.drawIslandFestival(id: String, left: Float, top: Float, width: Float, height: Float, alpha: Float, t: Float) {
    if (alpha <= 0.01f || height < 8f) return
    val sway = sin(t * 2f * Math.PI.toFloat())
    val right = left + width
    val bottom = top + height
    val u = 1.dp.toPx()
    when (id) {
        "christmas" -> {
            // Bells on short ribbons under the pill, swinging a little out of step.
            fun bell(x: Float, phase: Float, gold: Boolean) {
                val swing = sin((t + phase) * 2f * Math.PI.toFloat()) * 12f
                rotate(swing, Offset(x, bottom - 1f)) {
                    drawLine(Color(0xFFE53935).copy(alpha = alpha), Offset(x, bottom - 1f), Offset(x, bottom + 4 * u), 1.4f * u, cap = StrokeCap.Round)
                    val bodyTop = bottom + 4 * u
                    val body = Path().apply {
                        moveTo(x - 1.8f * u, bodyTop + 0.4f * u)
                        quadraticBezierTo(x - 2.4f * u, bodyTop + 4.6f * u, x - 4f * u, bodyTop + 6f * u)
                        lineTo(x + 4f * u, bodyTop + 6f * u)
                        quadraticBezierTo(x + 2.4f * u, bodyTop + 4.6f * u, x + 1.8f * u, bodyTop + 0.4f * u)
                        quadraticBezierTo(x, bodyTop - 1f * u, x - 1.8f * u, bodyTop + 0.4f * u)
                        close()
                    }
                    val metal = if (gold) listOf(Color(0xFFFFE082), Color(0xFFFFB300)) else listOf(Color(0xFFF5F5F5), Color(0xFFB0BEC5))
                    drawPath(body, Brush.verticalGradient(metal, bodyTop, bodyTop + 6f * u), alpha = alpha)
                    drawCircle(Color(0xFFB71C1C).copy(alpha = alpha), 1.1f * u, Offset(x, bodyTop + 6.6f * u))
                }
            }
            bell(left + width * 0.30f, 0f, true)
            bell(left + width * 0.70f, 0.35f, false)
            // The cap on the top-right corner, tipped over to the right, with a white brim and pom.
            val cx = right - height * 0.38f
            rotate(18f + sway * 3f, Offset(cx, top + 2 * u)) {
                val capW = height * 0.62f
                val cap = Path().apply {
                    moveTo(cx - capW / 2f, top + 2 * u)
                    quadraticBezierTo(cx - capW * 0.1f, top - capW * 0.9f, cx + capW * 0.75f, top - capW * 0.35f)
                    lineTo(cx + capW / 2f, top + 2 * u)
                    close()
                }
                drawPath(cap, Brush.verticalGradient(listOf(Color(0xFFEF5350), Color(0xFFC62828)), top - capW, top), alpha = alpha)
                drawRoundRect(Color.White.copy(alpha = alpha), Offset(cx - capW / 2f - u, top), Size(capW + 2 * u, 3.2f * u),
                    androidx.compose.ui.geometry.CornerRadius(1.6f * u))
                drawCircle(Color.White.copy(alpha = alpha), 2.2f * u, Offset(cx + capW * 0.75f, top - capW * 0.35f))
            }
        }
        "sankranti" -> {
            // A kite flying off the right end on a curved string.
            val kx = right + 4 * u + sway * 2 * u
            val ky = top + height * 0.15f - sway * u
            val string = Path().apply { moveTo(right - 6 * u, top + height * 0.7f); quadraticBezierTo(right + 2 * u, top + height * 0.9f, kx, ky + 5 * u) }
            drawPath(string, Color.White.copy(alpha = 0.6f * alpha), style = Stroke(0.8f * u))
            rotate(-14f + sway * 6f, Offset(kx, ky)) {
                val s = 5.5f * u
                val kite = Path().apply { moveTo(kx, ky - s); lineTo(kx + s * 0.8f, ky); lineTo(kx, ky + s); lineTo(kx - s * 0.8f, ky); close() }
                drawPath(kite, Brush.linearGradient(listOf(Color(0xFFFF7043), Color(0xFFFFCA28)), Offset(kx - s, ky - s), Offset(kx + s, ky + s)), alpha = alpha)
                drawLine(Color.White.copy(alpha = 0.7f * alpha), Offset(kx, ky - s), Offset(kx, ky + s), 0.6f * u)
                drawLine(Color.White.copy(alpha = 0.7f * alpha), Offset(kx - s * 0.8f, ky), Offset(kx + s * 0.8f, ky), 0.6f * u)
            }
        }
        "diwali", "kartika_deepam" -> {
            val x = right - height * 0.45f
            val flame = 1f + 0.12f * sway
            drawCircle(Brush.radialGradient(listOf(Color(0xFFFFB300).copy(alpha = 0.55f * alpha), Color.Transparent), Offset(x, top - 1 * u), 7 * u), 7 * u, Offset(x, top - u))
            val f = Path().apply { moveTo(x, top - 6 * u * flame); quadraticBezierTo(x + 2.4f * u, top - 1.5f * u, x, top + 0.5f * u); quadraticBezierTo(x - 2.4f * u, top - 1.5f * u, x, top - 6 * u * flame); close() }
            drawPath(f, Brush.verticalGradient(listOf(Color(0xFFFFF59D), Color(0xFFFF8F00)), top - 6 * u, top), alpha = alpha)
        }
        "eid_al_fitr", "eid_al_adha", "ramadan", "mawlid", "hijri_new_year", "shab_e_barat" -> {
            val x = right - height * 0.4f
            rotate(sway * 10f, Offset(x, bottom - 1f)) {
                drawLine(Color(0xFFFFD54F).copy(alpha = alpha), Offset(x, bottom - 1f), Offset(x, bottom + 3 * u), 1f * u)
                drawRoundRect(Brush.verticalGradient(listOf(Color(0xFFFFE082), Color(0xFFFF8F00)), bottom + 3 * u, bottom + 11 * u),
                    Offset(x - 2.6f * u, bottom + 3 * u), Size(5.2f * u, 8 * u), androidx.compose.ui.geometry.CornerRadius(2 * u), alpha = alpha)
            }
            val cx = left + height * 0.42f
            drawCircle(Color(0xFFFFE082).copy(alpha = alpha), 3.4f * u, Offset(cx, top - 0.5f * u))
            drawCircle(Color(0xFF101010).copy(alpha = alpha), 3f * u, Offset(cx + 1.6f * u, top - 1.4f * u))
        }
        else -> {
            val x = right - height * 0.4f
            val k = 0.7f + 0.3f * ((sway + 1f) / 2f)
            val s = 3.5f * u * k
            val star = Path().apply { moveTo(x, top - s * 2); lineTo(x + s * 0.4f, top - s * 0.4f); lineTo(x + s * 2, top); lineTo(x + s * 0.4f, top + s * 0.4f)
                lineTo(x, top + s * 2); lineTo(x - s * 0.4f, top + s * 0.4f); lineTo(x - s * 2, top); lineTo(x - s * 0.4f, top - s * 0.4f); close() }
            drawPath(star, Color.White.copy(alpha = 0.85f * alpha))
        }
    }
}
