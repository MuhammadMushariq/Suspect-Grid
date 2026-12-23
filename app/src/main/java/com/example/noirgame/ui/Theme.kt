package com.noirgame.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Color tokens from DESIGN.md. */
object NoirPalette {
    val Night = Color(0xFF0D0D0F)
    val Smoke = Color(0xFF1A1A1D)
    val Line = Color(0xFF36343B)
    val Paper = Color(0xFFE8DFC8)
    val Plate = Color(0xFFDDD2B6)
    val PaperRule = Color(0xFFC4B796)
    val Sepia = Color(0xFF5A4B37)
    val SepiaFaded = Color(0xFF8C7E68)
    val Halo = Color(0xFFD9CCAE)
    val HaloFaded = Color(0xFFDDD3BC)
    val Ink = Color(0xFF1C1A17)
    val Brass = Color(0xFFC9A24A)
    val OnBrass = Color(0xFF141210)
    val Blood = Color(0xFFB3261E)
    val BloodBright = Color(0xFFD0453C)
    val InkBlue = Color(0xFF2E5A94)
    /** Inspector blue for text on dark backgrounds (InkBlue is too dark there). */
    val InkBlueBright = Color(0xFF6E9BD6)
    val Charcoal = Color(0xFF26252A)
    val CharcoalPlate = Color(0xFF1E1D22)
    val Chalk = Color(0xFF9A968F)
    val Text = Color(0xFFEDE6D6)
    val Muted = Color(0xFFA39A88)
    val Disabled = Color(0xFF3A3940)

    // Older names still used by some screens.
    val Background = Night
    val Surface = Smoke
    val Gold = Brass
    val Badge = InkBlue
}

fun roleColor(isKiller: Boolean): Color = if (isKiller) NoirPalette.Blood else NoirPalette.InkBlue

private val NoirColors = darkColorScheme(
    primary = NoirPalette.Brass,
    onPrimary = NoirPalette.OnBrass,
    secondary = NoirPalette.InkBlue,
    background = NoirPalette.Night,
    onBackground = NoirPalette.Text,
    surface = NoirPalette.Smoke,
    onSurface = NoirPalette.Text,
    surfaceVariant = NoirPalette.Smoke,
    outline = NoirPalette.Line,
    error = NoirPalette.BloodBright,
)

private val NoirTypography = Typography(
    displayMedium = TextStyle(fontFamily = NoirFonts.Display, fontWeight = FontWeight.Black, fontSize = 44.sp),
    headlineMedium = TextStyle(fontFamily = NoirFonts.Display, fontWeight = FontWeight.Bold, fontSize = 28.sp),
    titleLarge = TextStyle(fontFamily = NoirFonts.Display, fontWeight = FontWeight.Bold, fontSize = 22.sp),
    bodyLarge = TextStyle(fontFamily = NoirFonts.Body, fontSize = 16.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontFamily = NoirFonts.Body, fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontFamily = NoirFonts.Body, fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = NoirFonts.Body, fontWeight = FontWeight.SemiBold, fontSize = 15.sp),
)

@Composable
fun NoirTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = NoirColors, typography = NoirTypography, content = content)
}
