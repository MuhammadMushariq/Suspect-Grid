package com.noirgame.ui

import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
// R lives in your app's package. Change this line if your namespace isn't com.example.noirgame.
import com.example.noirgame.R

/**
 * The three typefaces from DESIGN.md. The .ttf files go in app/src/main/res/font/.
 *
 * Don't have the fonts yet? Temporarily replace the three lines below with:
 *   val Display: FontFamily = FontFamily.Serif
 *   val Typewriter: FontFamily = FontFamily.Monospace
 *   val Body: FontFamily = FontFamily.SansSerif
 * and delete the R import above.
 */
object NoirFonts {
    val Display = FontFamily(
        Font(R.font.playfair_display_regular, FontWeight.Normal),
        Font(R.font.playfair_display_bold, FontWeight.Bold),
        Font(R.font.playfair_display_black, FontWeight.Black),
    )
    val Typewriter = FontFamily(Font(R.font.special_elite_regular, FontWeight.Normal))
    val Body = FontFamily(
        Font(R.font.inter_regular, FontWeight.Normal),
        Font(R.font.inter_semibold, FontWeight.SemiBold),
    )
}
