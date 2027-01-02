package io.molly.music.ui
import io.molly.music.Nav
import io.molly.music.Screen

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

/** Exact colour tokens from Molly's mockup comparison. */
val MmBlack = Color(0xFF171315)
val MmDarkGray = Color(0xFF6B5A5F)
val MmOffWhite = Color(0xFFFFF7F8)
val MmLightPink = Color(0xFFE5B8BC)
val MmGray = Color(0xFFA39DA0)
val MmBlack2 = Color(0xFF161617)
val MmRed = Color(0xFF9B1B3A)
val MmWhite = Color(0xFFFFFFFF)
val MmLightPink2 = Color(0xFFEFC3CA)
val MmBlack3 = Color(0xFF0A0A0B)
val MmLightPink3 = Color(0xFFFAEAEC)
val MmDarkPink = Color(0xFF4B2E32)

data class Palette(
    val bg: Color,
    val card: Color,
    val ink: Color,
    val sub: Color,
    val faint: Color,
    val line: Color,
    val pink: Color,
    val pinkSoft: Color,
    val chipBorder: Color,
    val field: Color,
    val backBg: Color,
    val navBg: Color,
    val dark: Boolean,
    val danger: Color,
    val onInk: Color,
)

val LightPalette = Palette(
    bg = MmLightPink3,
    card = MmOffWhite,
    ink = MmBlack,
    sub = MmDarkGray,
    faint = MmGray,
    line = MmLightPink2,
    pink = MmLightPink,
    pinkSoft = MmLightPink,
    chipBorder = MmGray,
    field = Color.Transparent,
    backBg = MmLightPink,
    navBg = MmOffWhite,
    dark = false,
    danger = MmRed,
    onInk = MmOffWhite,
)

val DarkPalette = Palette(
    bg = MmBlack3,
    card = MmBlack2,
    ink = MmLightPink2,
    sub = MmGray,
    faint = MmDarkGray,
    line = MmDarkGray,
    pink = MmLightPink2,
    pinkSoft = MmBlack2,
    chipBorder = MmDarkGray,
    field = Color.Transparent,
    backBg = MmBlack2,
    navBg = MmBlack2,
    dark = true,
    danger = MmLightPink,
    onInk = MmBlack2,
)

val LocalPalette = staticCompositionLocalOf { LightPalette }
val P: Palette @Composable get() = LocalPalette.current

@Composable
fun MollyTheme(appearance: String, content: @Composable () -> Unit) {
    val dark = when (appearance) {
        "dark" -> true
        "light" -> false
        else -> isSystemInDarkTheme()
    }
    val p = if (dark) DarkPalette else LightPalette
    val scheme = if (dark) darkColorScheme(background = p.bg, surface = p.bg, primary = p.ink)
    else lightColorScheme(background = p.bg, surface = p.bg, primary = p.ink)
    val view = androidx.compose.ui.platform.LocalView.current
    if (!view.isInEditMode) {
        androidx.compose.runtime.SideEffect {
            (view.context as? android.app.Activity)?.let { activity ->
                androidx.core.view.WindowInsetsControllerCompat(activity.window, view).apply {
                    isAppearanceLightStatusBars = !dark
                    isAppearanceLightNavigationBars = !dark
                }
            }
        }
    }
    // No dark pressed highlight anywhere: Molly asked to remove the gray pressed block.
    @OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
    CompositionLocalProvider(LocalPalette provides p, androidx.compose.material3.LocalRippleConfiguration provides null) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

/** Playlist cover colours, left to right on pages 10 and 12. */
val CoverColors = listOf(
    MmLightPink, Color(0xFFF6D3C4), Color(0xFFF6E3A8), Color(0xFFE6EBB0),
    Color(0xFFCFE8BE), Color(0xFFC3E6DC), Color(0xFFC6DDF2),
)
val CoverIcons = listOf("headphones", "music", "moon", "bolt", "coffee", "sun", "heart", "star", "leaf", "car")
