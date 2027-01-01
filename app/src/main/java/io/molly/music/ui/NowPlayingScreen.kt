package io.molly.music.ui

import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.Nav
import io.molly.music.capture.NowPlaying
import io.molly.music.capture.TrackIdentity
import io.molly.music.data.Store
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Latest mockup 播放中: vinyl, progress, previous / pause / next, volume knob. */
@Composable
fun NowPlayingScreen(store: Store, nav: Nav) {
    val ctx = LocalContext.current
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { while (true) { delay(1000); tick++ } }
    tick
    val v = store.version
    val np = NowPlaying
    val live = np.active
    val play = if (live) store.plays.firstOrNull { it.id == np.playId } else null
    val title = if (live) np.title else ""
    val artist = play?.artist?.ifBlank { np.artist } ?: np.artist
    val genre = store.displayGenre(play?.genre ?: "Unknown")
    val pos = if (live) np.positionNow() else 0L
    val dur = if (live) np.durationMs else 0L
    val frac = if (dur > 0) (pos.toFloat() / dur).coerceIn(0f, 1f) else 0f
    val count = remember(v, title, artist) {
        if (title.isBlank()) 0 else store.plays.count { TrackIdentity.sameSong(it.title, it.artist, title, artist) }
    }
    val sceneName = run {
        val id = store.lastSceneId ?: return@run null
        val started = play?.startMs ?: 0L
        if (live && store.lastSceneAtMs >= started - 10 * 60_000L) store.scenes.firstOrNull { it.id == id }?.name else null
    }
    val am = remember { ctx.getSystemService(android.content.Context.AUDIO_SERVICE) as AudioManager }
    var volPct by remember {
        mutableIntStateOf(
            runCatching {
                val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
                Math.round(am.getStreamVolume(AudioManager.STREAM_MUSIC) * 100f / max)
            }.getOrDefault(0)
        )
    }
    fun setVol(pct: Int) {
        val p = pct.coerceIn(0, 100)
        volPct = p
        runCatching {
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, Math.round(max * p / 100f), 0)
        }
    }
    fun transport(action: String) {
        val c = np.controller ?: return
        runCatching {
            when (action) {
                "prev" -> c.transportControls.skipToPrevious()
                "next" -> c.transportControls.skipToNext()
                "toggle" -> if (np.playing) c.transportControls.pause() else c.transportControls.play()
            }
        }
    }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.height(28.dp))
            if (!live) {
                Spacer(Modifier.height(80.dp))
                Text("現在沒有正在播放的歌", color = P.sub, fontSize = 15.sp, textAlign = TextAlign.Center)
                return@Column
            }
            if (P.dark) PinkVinyl(248.dp, hole = Color(0xFF2A2A2C)) else DesignVinyl(248.dp)
            Spacer(Modifier.height(18.dp))
            Text(title, color = P.ink, fontSize = 28.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
            Text(listOf(artist, genre).filter { it.isNotBlank() }.joinToString(" · "), color = P.sub, fontSize = 15.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (P.dark) Color(0xFF3A3A3C) else Color(0xFFEFC3CA))) {
                if (frac > 0f) Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (P.dark) Color(0xFFF6D3D9) else P.ink))
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(fmtClock((pos / 1000).toInt()), color = P.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(if (dur > 0) fmtClock((dur / 1000).toInt()) else "–", color = P.sub, fontSize = 13.sp)
            }
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                RoundControl(false, "上一首") { transport("prev") } 
                RoundControl(true, if (np.playing) "暫停" else "播放") { transport("toggle") }
                RoundControl(false, "下一首") { transport("next") }
            }
            Spacer(Modifier.height(22.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("音量", color = P.sub, fontSize = 15.sp)
                VolumeKnob(volPct) { setVol(it) }
                Text("$volPct%", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(16.dp))
            val foot = listOfNotNull(
                np.appLabel.ifBlank { null },
                sceneName?.let { "場景「$it」" },
                "聽過 $count 次",
            ).joinToString(" · ")
            Text(foot, color = P.sub, fontSize = 13.sp, textAlign = TextAlign.Center)
        }
    }
}

@Composable
private fun RoundControl(big: Boolean, desc: String, onClick: () -> Unit) {
    val size = if (big) 72.dp else 58.dp
    val fill = if (big) P.ink else Color.Transparent
    val fg = if (big) P.onInk else P.ink
    Box(
        Modifier.size(size).clip(CircleShape).background(fill).border(1.5.dp, P.ink, CircleShape).clickNoRipple(onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            when (desc) {
                "上一首" -> "⏮"
                "下一首" -> "⏭"
                "暫停" -> "❚❚"
                else -> "▶"
            },
            color = fg, fontSize = if (big) 22.sp else 18.sp,
        )
    }
}

@Composable
private fun VolumeKnob(pct: Int, onChange: (Int) -> Unit) {
    val track = if (P.dark) Color(0xFF3A3A3C) else Color(0xFFE7C9CE)
    val active = if (P.dark) Color(0xFFF6D3D9) else Color(0xFF161213)
    val face = if (P.dark) Color(0xFF1B1B1D) else Color(0xFFFFF6F7)
    Canvas(
        Modifier.size(84.dp).pointerInput(Unit) {
            detectDragGestures { change, _ ->
                val c = Offset(size.width / 2f, size.height / 2f)
                val dx = change.position.x - c.x
                val dy = change.position.y - c.y
                var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                if (deg < 0) deg += 360f
                // 270 degree sweep starting at lower left
                val start = 135f
                var rel = deg - start
                if (rel < 0) rel += 360f
                if (rel <= 270f) onChange(Math.round(rel / 270f * 100f))
            }
        }
    ) {
        val r = size.minDimension / 2f - 6.dp.toPx()
        drawArc(track, 135f, 270f, false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(center.x - r, center.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
        drawArc(active, 135f, 270f * pct / 100f, false, style = Stroke(8.dp.toPx(), cap = StrokeCap.Round),
            topLeft = Offset(center.x - r, center.y - r), size = androidx.compose.ui.geometry.Size(r * 2, r * 2))
        drawCircle(face, r - 8.dp.toPx())
        val ang = Math.toRadians((135f + 270f * pct / 100f).toDouble())
        val inner = r * 0.35f
        val outer = r * 0.72f
        drawLine(
            active,
            Offset(center.x + inner * cos(ang).toFloat(), center.y + inner * sin(ang).toFloat()),
            Offset(center.x + outer * cos(ang).toFloat(), center.y + outer * sin(ang).toFloat()),
            strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round,
        )
    }
}
