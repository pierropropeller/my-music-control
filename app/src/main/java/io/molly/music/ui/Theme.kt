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
    bg = Color(0xFFFCE3E6),
    card = Color(0xFFFDECEE),
    ink = Color(0xFF141414),
    sub = Color(0xFF8C7F82),
    faint = Color(0xFFB9A9AC),
    line = Color(0xFFE9CDD1),
    pink = Color(0xFFF4C3CB),
    pinkSoft = Color(0xFFF8D5DA),
    chipBorder = Color(0xFFD9BFC3),
    field = Color(0xFFFCEDEF),
    backBg = Color(0xFFF3CDD3),
    navBg = Color(0xFFFDF1F2),
    dark = false,
    danger = Color(0xFFC2455A),
    onInk = Color(0xFFFFFFFF),
)

val DarkPalette = Palette(
    bg = Color(0xFF090909),
    card = Color(0xFF1B1B1D),
    ink = Color(0xFFF6D3D9),
    sub = Color(0xFFA89A9E),
    faint = Color(0xFF6E6468),
    line = Color(0xFF2A2A2C),
    pink = Color(0xFFF6D3D9),
    pinkSoft = Color(0xFF2A2426),
    chipBorder = Color(0xFF3A3A3C),
    field = Color(0xFF141414),
    backBg = Color(0xFF2A2426),
    navBg = Color(0xFF1B1B1D),
    dark = true,
    danger = Color(0xFFF08A9B),
    onInk = Color(0xFF1B1416),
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
    Color(0xFFF4C3CB), Color(0xFFF6D3C4), Color(0xFFF6E3A8), Color(0xFFE6EBB0),
    Color(0xFFCFE8BE), Color(0xFFC3E6DC), Color(0xFFC6DDF2),
)
val CoverIcons = listOf("headphones", "music", "moon", "bolt", "coffee", "sun", "heart", "star", "leaf", "car")
