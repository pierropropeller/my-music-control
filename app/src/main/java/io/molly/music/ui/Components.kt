package io.molly.music.ui
import io.molly.music.Nav
import io.molly.music.Screen

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

@Composable
fun Modifier.clickNoRipple(onClick: () -> Unit): Modifier {
    val src = remember { MutableInteractionSource() }
    return this.clickable(interactionSource = src, indication = null, onClick = onClick)
}

@Composable
fun BackButton(onBack: () -> Unit) {
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(P.backBg).clickNoRipple(onBack),
        contentAlignment = Alignment.Center
    ) {
        MmIcon(io.molly.music.R.drawable.ic_mm_back, "返回", P.ink, 30.dp)
    }
}

@Composable
fun PageHeader(title: String, onBack: () -> Unit, trailing: (@Composable () -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        BackButton(onBack)
        Spacer(Modifier.width(14.dp))
        Text(title, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = P.ink, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        trailing?.invoke()
    }
}

@Composable
fun Pill(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    dashed: Boolean = false,
    hPad: Dp = 18.dp,
    borderColor: Color = P.chipBorder,
) {
    val shape = RoundedCornerShape(50)
    var m = modifier.height(44.dp).clip(shape)
    m = if (selected) m.background(P.ink) else m.border(1.dp, if (dashed) P.faint else borderColor, shape)
    Box(m.clickNoRipple(onClick).padding(horizontal = hPad), contentAlignment = Alignment.Center) {
        Text(text, color = if (selected) P.onInk else P.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
    }
}

@Composable
fun SmallPill(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, selected: Boolean = false) {
    Box(
        modifier.height(40.dp).clip(RoundedCornerShape(50))
            .background(if (selected) P.ink else Color.Transparent)
            .border(1.dp, if (selected) P.ink else P.chipBorder, RoundedCornerShape(50))
            .clickNoRipple(onClick).padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center
    ) { Text(text, color = if (selected) P.onInk else P.ink, fontSize = 15.sp) }
}

@Composable
fun BlackButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true) {
    Box(
        modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50))
            .background(if (enabled) P.ink else P.faint).then(if (enabled) Modifier.clickNoRipple(onClick) else Modifier),
        contentAlignment = Alignment.Center
    ) { Text(text, color = P.onInk, fontSize = 17.sp, fontWeight = FontWeight.SemiBold) }
}

@Composable
fun OutlineButton(text: String, onClick: () -> Unit, modifier: Modifier = Modifier, color: Color = P.ink) {
    Box(
        modifier.fillMaxWidth().height(56.dp).clip(RoundedCornerShape(50)).border(1.2.dp, color.copy(alpha = 0.7f), RoundedCornerShape(50))
            .clickNoRipple(onClick),
        contentAlignment = Alignment.Center
    ) { Text(text, color = color, fontSize = 17.sp, fontWeight = FontWeight.Medium) }
}

@Composable
fun MollySwitch(checked: Boolean, onChange: (Boolean) -> Unit) {
    val w = 52.dp; val h = 30.dp
    val track = if (checked) P.ink else Color.Transparent
    Box(
        Modifier.size(w, h).clip(RoundedCornerShape(50)).background(track)
            .border(1.5.dp, if (checked) P.ink else P.ink.copy(alpha = 0.8f), RoundedCornerShape(50))
            .clickNoRipple { onChange(!checked) }
            .padding(4.dp)
    ) {
        Box(
            Modifier.align(if (checked) Alignment.CenterEnd else Alignment.CenterStart)
                .size(22.dp).clip(CircleShape)
                .background(if (checked) P.onInk else Color.Transparent)
                .border(if (checked) 0.dp else 2.dp, if (checked) Color.Transparent else P.ink, CircleShape)
        )
    }
}

@Composable
fun RadioDot(selected: Boolean) {
    Box(
        Modifier.size(26.dp).clip(CircleShape).border(1.5.dp, P.ink, CircleShape),
        contentAlignment = Alignment.Center
    ) {
        if (selected) Box(Modifier.size(14.dp).clip(CircleShape).background(P.ink))
    }
}

@Composable
fun CheckBox(checked: Boolean) {
    Box(
        Modifier.size(26.dp).clip(RoundedCornerShape(7.dp))
            .background(if (checked) P.ink else Color.Transparent)
            .border(1.5.dp, P.ink, RoundedCornerShape(7.dp)),
        contentAlignment = Alignment.Center
    ) {
        if (checked) Icon(Icons.Outlined.Check, null, tint = P.onInk, modifier = Modifier.size(18.dp))
    }
}

@Composable
fun Chevron(modifier: Modifier = Modifier) {
    MmIcon(io.molly.music.R.drawable.ic_mm_chevron_right, null, P.sub, 20.dp, modifier)
}

@Composable
fun HairLine(modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(1.dp).background(P.line))
}

@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, color = P.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, modifier = modifier)
}

fun glyphIcon(name: String): ImageVector = when (name) {
    "headphones" -> Icons.Outlined.Headphones
    "music" -> Icons.Outlined.MusicNote
    "moon" -> Icons.Outlined.DarkMode
    "bolt" -> Icons.Outlined.Bolt
    "coffee" -> Icons.Outlined.Coffee
    "sun" -> Icons.Outlined.WbSunny
    "heart" -> Icons.Outlined.FavoriteBorder
    "home" -> Icons.Outlined.Home
    "bag" -> Icons.Outlined.WorkOutline
    "mute" -> Icons.Outlined.VolumeOff
    else -> Icons.Outlined.MusicNote
}

/** Black vinyl record with a coloured label, matching the supplied vinyl SVG. */
@Composable
fun Vinyl(size: Dp, label: Color, icon: String, cover: androidx.compose.ui.graphics.ImageBitmap? = null, labelText: String? = null, uploadBadge: Boolean = false, onUpload: (() -> Unit)? = null) {
    val pinkRecord = P.dark
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val r = this.size.minDimension / 2f
            drawCircle(if (pinkRecord) MmLightPink2 else MmBlack, r)
            val period = 5.dp.toPx()
            val band = if (pinkRecord) 2.dp.toPx() else 3.dp.toPx()
            var n = 0
            while (true) {
                val inner = n * period + band
                if (inner >= r) break
                val outer = minOf((n + 1) * period, r)
                val w = outer - inner
                if (w > 0f) drawCircle(if (pinkRecord) Color(0xFFD9A0AB) else Color(0xFF3A3236), inner + w / 2f, style = Stroke(width = w))
                n++
            }
        }
        // Dark mode: pink grooves + dark icon well. Light mode keeps Molly's chosen label colour.
        val well = when {
            cover != null -> Color.Transparent
            P.dark -> P.card
            else -> label
        }
        Box(Modifier.size(size * 0.52f).clip(CircleShape).background(well), contentAlignment = Alignment.Center) {
            if (cover != null) {
                androidx.compose.foundation.Image(cover, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
            } else if (labelText != null) {
                Text(labelText, color = P.sub, fontSize = (size.value * 0.075f).sp)
            } else {
                MmIcon(coverIconRes(icon), null, P.ink, size * 0.24f)
            }
        }
        if (uploadBadge) {
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 2.dp).size(size * 0.27f).clip(CircleShape)
                    .background(P.ink).border(3.dp, P.bg, CircleShape)
                    .clickNoRipple { onUpload?.invoke() },
                contentAlignment = Alignment.Center
            ) {
                MmIcon(io.molly.music.R.drawable.ic_mm_upload, "上載封面", P.onInk, size * 0.14f)
            }
        }
    }
}

@Composable
fun AppBadge(label: String, pkg: String) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val style = io.molly.music.MollyApp.instance.store.appBadgeStyle
    if (style == "notification") {
        NotificationBadge(label, pkg)
        return
    }
    val icon = remember(pkg) {
        io.molly.music.data.AppIcons.loadBitmap(ctx, pkg)
    }
    val light = remember(icon) { icon?.let { io.molly.music.data.AppIcons.isLightMonochrome(it) } ?: true }
    val shape = RoundedCornerShape(6.dp)
    if (icon != null && !light) {
        // Real launcher icon, clipped to the mockup's rounded square.
        androidx.compose.foundation.Image(
            bitmap = icon.asImageBitmap(),
            contentDescription = label,
            modifier = Modifier.size(20.dp).clip(shape),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
    } else {
        // White / monochrome icon (or none): put it on a rounded square of the app's pink family,
        // colour chosen from the package name so it stays the same every time.
        val bg = Color(badgeColor(pkg))
        Box(Modifier.size(20.dp).clip(shape).background(bg), contentAlignment = Alignment.Center) {
            if (icon != null) {
                androidx.compose.foundation.Image(
                    bitmap = icon.asImageBitmap(),
                    contentDescription = label,
                    modifier = Modifier.size(14.dp),
                    contentScale = androidx.compose.ui.layout.ContentScale.Fit,
                )
            } else {
                val letter = when {
                    label.contains("B站") || pkg.contains("bili") -> "B"
                    label.contains("YouTube", true) || pkg.contains("youtube") -> "Y"
                    label.isNotEmpty() -> label.take(1).uppercase()
                    else -> "?"
                }
                Text(letter, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}

/** Molly's extra option: notification small icon, tinted white, on a pink-family rounded square. */
@Composable
fun NotificationBadge(label: String, pkg: String) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val glyph = remember(pkg) {
        io.molly.music.data.AppIcons.loadNotificationBitmap(ctx, pkg)?.let { io.molly.music.data.AppIcons.toWhite(it) }
    }
    val bg = Color(badgeColor(pkg))
    Box(Modifier.size(20.dp).clip(RoundedCornerShape(6.dp)).background(bg), contentAlignment = Alignment.Center) {
        if (glyph != null) {
            androidx.compose.foundation.Image(
                bitmap = glyph.asImageBitmap(),
                contentDescription = label,
                modifier = Modifier.size(14.dp),
                contentScale = androidx.compose.ui.layout.ContentScale.Fit,
            )
        } else {
            val letter = when {
                label.contains("B站") || pkg.contains("bili") -> "B"
                label.contains("YouTube", true) || pkg.contains("youtube") -> "Y"
                label.isNotEmpty() -> label.take(1).uppercase()
                else -> "?"
            }
            Text(letter, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private val BadgePalette = longArrayOf(
    0xFFC9556A, 0xFFB5485E, 0xFFD46A7E, 0xFFA8445A, 0xFFCC6076, 0xFF9E3F55, 0xFFBE5268, 0xFFD9788A,
)

fun badgeColor(pkg: String): Long {
    var h = 0
    for (c in pkg) h = h * 31 + c.code
    val idx = ((h % BadgePalette.size) + BadgePalette.size) % BadgePalette.size
    return BadgePalette[idx]
}

enum class Tab(val label: String) { RECORDS("記錄"), PLAYLISTS("歌單"), SCENES("場景"), SETTINGS("設定") }

@Composable
fun BottomNav(current: Tab, onSelect: (Tab) -> Unit) {
    // Hug the four tabs: no full-width bar and no SpaceAround creating empty side gaps.
    Box(
        Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(bottom = 24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(
            Modifier.wrapContentWidth().height(64.dp).clip(RoundedCornerShape(32.dp))
                .background(P.navBg)
                .padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                val sel = t == current
                val pill = P.ink
                val onPill = P.onInk
                val idle = P.sub
                Row(
                    Modifier.then(if (sel) Modifier.wrapContentWidth() else Modifier.width(56.dp))
                        .height(48.dp).clip(RoundedCornerShape(24.dp))
                        .background(if (sel) pill else Color.Transparent)
                        .clickNoRipple { onSelect(t) }
                        .padding(horizontal = if (sel) 20.dp else 0.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center,
                ) {
                    val tint = if (sel) onPill else idle
                    MmIcon(
                        when (t) {
                            Tab.RECORDS -> io.molly.music.R.drawable.ic_mm_nav_records
                            Tab.PLAYLISTS -> io.molly.music.R.drawable.ic_mm_nav_playlists
                            Tab.SCENES -> io.molly.music.R.drawable.ic_mm_nav_scenes
                            Tab.SETTINGS -> io.molly.music.R.drawable.ic_mm_nav_settings
                        },
                        t.label, tint, 22.dp,
                    )
                    if (sel) {
                        Spacer(Modifier.width(8.dp))
                        Text(t.label, color = tint, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                    }
                }
            }
        }
    }
}

@Composable
fun BarsIcon(tint: Color) {
    Canvas(Modifier.size(24.dp)) {
        val hs = listOf(0.45f, 0.8f, 0.6f, 0.95f)
        val w = size.width
        hs.forEachIndexed { i, h ->
            val x = w * (0.18f + i * 0.21f)
            drawLine(tint, Offset(x, size.height * 0.9f), Offset(x, size.height * (0.9f - h * 0.8f)), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
        }
    }
}

@Composable
fun AddFab(onClick: () -> Unit, modifier: Modifier = Modifier) {
    Box(
        modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(P.ink).clickNoRipple(onClick),
        contentAlignment = Alignment.Center
    ) { Icon(Icons.Outlined.Add, "新增", tint = P.onInk, modifier = Modifier.size(30.dp)) }
}
