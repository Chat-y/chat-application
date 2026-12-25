package com.example.chat.ui.core.theme

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import com.example.chat.R

/**
 * More fonts for the font picker (owner, 2026-12-25). All are SIL OFL 1.1 faces bundled in res/font, with their
 * licences in assets/font-licenses/. Most are variable fonts, so every weight comes from one file.
 */
object ChatyBundledFonts {
    /** Picker name -> bundled family key used by ChatyTypographySpec. */
    val names: List<String> = listOf(
        "Inter", "Manrope", "DM Sans", "Outfit", "Plus Jakarta", "Sora", "Urbanist", "Poppins",
        "Space Grotesk", "Playfair", "Lora", "JetBrains Mono",
    )

    @OptIn(ExperimentalTextApi::class)
    private fun variable(res: Int): FontFamily = FontFamily(
        listOf(300, 400, 500, 600, 700, 800).map { w ->
            Font(res, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w)))
        },
    )

    fun family(name: String): FontFamily? = when (name) {
        "Inter" -> variable(R.font.chaty_inter)
        "Manrope" -> variable(R.font.chaty_manrope)
        "DM Sans" -> variable(R.font.chaty_dmsans)
        "Outfit" -> variable(R.font.chaty_outfit)
        "Plus Jakarta" -> variable(R.font.chaty_plusjakartasans)
        "Sora" -> variable(R.font.chaty_sora)
        "Urbanist" -> variable(R.font.chaty_urbanist)
        "Space Grotesk" -> variable(R.font.chaty_spacegrotesk)
        "Playfair" -> variable(R.font.chaty_playfairdisplay)
        "Lora" -> variable(R.font.chaty_lora)
        "JetBrains Mono" -> variable(R.font.chaty_jetbrainsmono)
        "Poppins" -> FontFamily(
            Font(R.font.chaty_poppins_400, FontWeight(400)), Font(R.font.chaty_poppins_600, FontWeight(600)),
            Font(R.font.chaty_poppins_600, FontWeight(700)),
        )
        else -> null
    }
}
