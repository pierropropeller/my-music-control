package io.molly.music.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import io.molly.music.R

/** An icon from Molly's 18:01 icon zip, tinted to [tint]. */
@Composable
fun MmIcon(res: Int, desc: String?, tint: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(res),
        contentDescription = desc,
        modifier = modifier.size(size),
        colorFilter = ColorFilter.tint(tint),
    )
}

/**
 * 18:01 record, drawn in dp so the grooves keep the mockup spacing at every size:
 * background:repeating-radial-gradient(circle,#171315 0 3px,#3A3236 3px 5px), pink label #EFC3CA
 * at 96/248 of the diameter. (The vinyl.svg copy only had 5 groove circles, which became few and
 * thick when scaled up to 248dp.)
 */
@Composable
fun DesignVinyl(size: Dp) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(Color(0xFF171315), r)
        val period = 5.dp.toPx()
        val dark = 3.dp.toPx()
        // Groove band n covers radius [n*5dp + 3dp, (n+1)*5dp]; stroke centred in the band.
        var n = 0
        while (true) {
            val inner = n * period + dark
            if (inner >= r) break
            val outer = minOf((n + 1) * period, r)
            val w = outer - inner
            if (w > 0f) drawCircle(Color(0xFF3A3236), inner + w / 2f, style = Stroke(width = w))
            n++
        }
        drawCircle(Color(0xFFEFC3CA), r * (96f / 248f))
    }
}

fun sceneIconRes(name: String): Int = when (name) {
    "home" -> R.drawable.ic_mm_scene_home
    "headphones" -> R.drawable.ic_mm_scene_headphones
    "bag" -> R.drawable.ic_mm_scene_briefcase
    "car" -> R.drawable.ic_mm_scene_car
    "moon" -> R.drawable.ic_mm_cover_moon
    "coffee" -> R.drawable.ic_mm_cover_coffee
    else -> R.drawable.ic_mm_nav_records
}

fun coverIconRes(name: String): Int = when (name) {
    "headphones" -> R.drawable.ic_mm_cover_headphones
    "music" -> R.drawable.ic_mm_nav_records
    "moon" -> R.drawable.ic_mm_cover_moon
    "bolt" -> R.drawable.ic_mm_cover_bolt
    "coffee" -> R.drawable.ic_mm_cover_coffee
    "sun" -> R.drawable.ic_mm_cover_sun
    "heart" -> R.drawable.ic_mm_cover_heart
    "leaf" -> R.drawable.ic_mm_cover_leaf
    "star" -> R.drawable.ic_mm_cover_star
    "car" -> R.drawable.ic_mm_cover_car
    else -> R.drawable.ic_mm_nav_records
}

/** Latest mockup pink record: pink grooves, used on the 播放中 card and the dark now-playing page. */
@Composable
fun PinkVinyl(size: Dp, hole: Color = MmBlack) {
    Canvas(Modifier.size(size)) {
        val r = this.size.minDimension / 2f
        drawCircle(MmLightPink2, r)
        val period = 5.dp.toPx()
        val band = 2.dp.toPx()
        var n = 0
        while (true) {
            val inner = n * period + band
            if (inner >= r) break
            val outer = minOf((n + 1) * period, r)
            val w = outer - inner
            if (w > 0f) drawCircle(Color(0xFFD9A0AB), inner + w / 2f, style = Stroke(width = w))
            n++
        }
        drawCircle(hole, r * 0.34f)
    }
}
