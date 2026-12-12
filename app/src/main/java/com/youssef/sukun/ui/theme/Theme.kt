package com.youssef.sukun.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.youssef.sukun.R

/**
 * Design copied in full from the user's HTML file (iOS style):
 * system grey background, white/dark cards, red accent #FA2D48,
 * green #34C759, pill bars, 34sp bold titles, IBM Plex Sans Arabic.
 */
object IosColors {
    // Light
    val BgLight = Color(0xFFF2F2F7)
    val CardLight = Color(0xFFFFFFFF)
    val InkLight = Color(0xFF000000)
    val MuteLight = Color(0x993C3C43)
    val SepLight = Color(0x293C3C43)
    val FillLight = Color(0x1F767680)
    val MatLight = Color(0xB8FFFFFF)
    // Dark
    val BgDark = Color(0xFF000000)
    val CardDark = Color(0xFF1C1C1E)
    val InkDark = Color(0xFFFFFFFF)
    val MuteDark = Color(0x99EBEBF5)
    val SepDark = Color(0x8C545458)
    val FillDark = Color(0x3D767680)
    val MatDark = Color(0xB82C2C2E)
    // Shared
    val Accent = Color(0xFFFA2D48)
    val On = Color(0xFF34C759)
    val ShareBlue = Color(0xFF0A84FF)
    val DeleteRed = Color(0xFFFF3B30)
}

val IosFonts = FontFamily(
    Font(R.font.ibm_plex_sans_arabic_regular, FontWeight.Normal),
    Font(R.font.ibm_plex_sans_arabic_medium, FontWeight.Medium),
    Font(R.font.ibm_plex_sans_arabic_semibold, FontWeight.SemiBold)
)

private val LightColors = lightColorScheme(
    primary = IosColors.Accent,
    background = IosColors.BgLight,
    surface = IosColors.CardLight,
    onBackground = IosColors.InkLight,
    onSurface = IosColors.InkLight
)

private val DarkColors = darkColorScheme(
    primary = IosColors.Accent,
    background = IosColors.BgDark,
    surface = IosColors.CardDark,
    onBackground = IosColors.InkDark,
    onSurface = IosColors.InkDark
)

private val IosTypography = Typography(
    displayLarge = TextStyle(fontFamily = IosFonts, fontSize = 34.sp, fontWeight = FontWeight.SemiBold),
    displayMedium = TextStyle(fontFamily = IosFonts, fontSize = 28.sp, fontWeight = FontWeight.SemiBold),
    headlineLarge = TextStyle(fontFamily = IosFonts, fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleLarge = TextStyle(fontFamily = IosFonts, fontSize = 22.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontFamily = IosFonts, fontSize = 17.sp, fontWeight = FontWeight.Medium),
    titleSmall = TextStyle(fontFamily = IosFonts, fontSize = 15.sp, fontWeight = FontWeight.Medium),
    bodyLarge = TextStyle(fontFamily = IosFonts, fontSize = 17.sp),
    bodyMedium = TextStyle(fontFamily = IosFonts, fontSize = 15.sp),
    bodySmall = TextStyle(fontFamily = IosFonts, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = IosFonts, fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontFamily = IosFonts, fontSize = 13.sp),
    labelSmall = TextStyle(fontFamily = IosFonts, fontSize = 11.sp, fontWeight = FontWeight.Medium)
)

/** Hue (0..360) derived from a title, like the HTML's hue() helper. */
fun hueFor(title: String): Float {
    var h = 0
    for (c in title) h = (h * 31 + c.code) % 360
    return h.toFloat()
}

/** The HTML's two-stop hue gradient, used for covers and artwork. */
fun hueGradient(title: String): Brush {
    val h = hueFor(title)
    return Brush.linearGradient(
        listOf(
            Color.hsl(h, 0.85f, 0.60f),
            Color.hsl((h + 55f) % 360f, 0.80f, 0.42f)
        )
    )
}

@Composable
fun NaghmaTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colors = if (darkTheme) DarkColors else LightColors
    MaterialTheme(
        colorScheme = colors,
        typography = IosTypography,
        content = {
            CompositionLocalProvider(
                LocalNaghmaColors provides if (darkTheme) DarkNaghmaColors else LightNaghmaColors
            ) {
                content()
            }
        }
    )
}

// ===== Compatibility bridge =====
// The app's screens access the palette through NaghmaColors; every value
// below is literally the matching IosColors constant above, so there is a
// single source of truth for the design.

data class NaghmaColors(
    val bg: Color,
    val card: Color,
    val ink: Color,
    val mute: Color,
    val sep: Color,
    val fill: Color,
    val mat: Color,
    val acc: Color,
    val on: Color,
)

private val LightNaghmaColors = NaghmaColors(
    bg = IosColors.BgLight,
    card = IosColors.CardLight,
    ink = IosColors.InkLight,
    mute = IosColors.MuteLight,
    sep = IosColors.SepLight,
    fill = IosColors.FillLight,
    mat = IosColors.MatLight,
    acc = IosColors.Accent,
    on = IosColors.On,
)

private val DarkNaghmaColors = NaghmaColors(
    bg = IosColors.BgDark,
    card = IosColors.CardDark,
    ink = IosColors.InkDark,
    mute = IosColors.MuteDark,
    sep = IosColors.SepDark,
    fill = IosColors.FillDark,
    mat = IosColors.MatDark,
    acc = IosColors.Accent,
    on = IosColors.On,
)

val LocalNaghmaColors = compositionLocalOf { LightNaghmaColors }

/** Extension to access the design palette easily. */
@Composable
fun naghmaColors(): NaghmaColors = LocalNaghmaColors.current
