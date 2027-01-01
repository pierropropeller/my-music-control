package io.molly.music.ui

import android.media.AudioManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.Nav
import io.molly.music.R
import io.molly.music.capture.NowPlaying
import io.molly.music.capture.TrackIdentity
import io.molly.music.data.Store
import kotlinx.coroutines.delay
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin

/** Latest mockup 播放中: centred vinyl, progress, icon transport controls and a larger volume knob. */
@Composable
fun NowPlayingScreen(store: Store, nav: Nav) {
    val ctx = LocalContext.current
    val np = NowPlaying
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            // A notification is not guaranteed after unlock; the controller is the source of truth.
            np.refreshFromController()
            delay(250)
            tick++
        }
    }
    tick
    val v = store.version
    val live = np.active
    val play = store.plays.firstOrNull { it.id == np.playId }
    val title = np.title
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
        np.refreshFromController()
    }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            if (!live) {
                Text("現在沒有正在播放的歌", color = P.sub, fontSize = 15.sp, textAlign = TextAlign.Center)
                return@Column
            }
            if (P.dark) PinkVinyl(248.dp, hole = MmBlack2) else DesignVinyl(248.dp)
            Spacer(Modifier.height(20.dp))
            Text(
                title, color = P.ink, fontSize = 26.sp, lineHeight = 32.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                listOf(artist, genre).filter { it.isNotBlank() }.joinToString(" · "),
                color = P.sub, fontSize = 15.sp, lineHeight = 21.sp, textAlign = TextAlign.Center,
                maxLines = 2, overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(18.dp))
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(if (P.dark) MmDarkGray else MmLightPink2)) {
                if (frac > 0f) Box(Modifier.fillMaxWidth(frac).height(8.dp).clip(RoundedCornerShape(4.dp)).background(P.ink))
            }
            Row(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                Text(fmtClock((pos / 1000).toInt()), color = P.sub, fontSize = 13.sp, modifier = Modifier.weight(1f))
                Text(if (dur > 0) fmtClock((dur / 1000).toInt()) else "–", color = P.sub, fontSize = 13.sp)
            }
            Spacer(Modifier.height(20.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(28.dp)) {
                RoundControl(false, "上一首") { transport("prev") }
                RoundControl(true, if (np.playing) "暫停" else "播放") { transport("toggle") }
                RoundControl(false, "下一首") { transport("next") }
            }
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("音量", color = P.sub, fontSize = 15.sp)
                VolumeKnob(volPct) { setVol(it) }
                Text("$volPct%", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.height(18.dp))
            val foot = listOfNotNull(
                np.appLabel.ifBlank { null },
                sceneName?.let { "場景「$it」" },
                "聽過 $count 次",
            ).joinToString(" · ")
            Text(foot, color = P.sub, fontSize = 13.sp, lineHeight = 19.sp, textAlign = TextAlign.Center)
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
        MmIcon(
            when (desc) {
                "上一首" -> R.drawable.ic_mm_previous
                "下一首" -> R.drawable.ic_mm_next
                "暫停" -> R.drawable.ic_mm_pause
                else -> R.drawable.ic_mm_play
            },
            desc, fg, if (big) 26.dp else 24.dp,
        )
    }
}

@Composable
private fun VolumeKnob(pct: Int, onChange: (Int) -> Unit) {
    val track = if (P.dark) MmDarkGray else MmLightPink2
    val active = P.ink
    val face = P.card
    Canvas(
        Modifier.size(112.dp).pointerInput(Unit) {
            detectDragGestures { change, _ ->
                val c = Offset(size.width / 2f, size.height / 2f)
                val dx = change.position.x - c.x
                val dy = change.position.y - c.y
                var deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat() + 90f
                if (deg < 0) deg += 360f
                val start = 135f
                var rel = deg - start
                if (rel < 0) rel += 360f
                if (rel <= 270f) onChange(Math.round(rel / 270f * 100f))
            }
        }
    ) {
        val arcWidth = 10.dp.toPx()
        val r = size.minDimension / 2f - arcWidth / 2f
        val arcSize = Size(r * 2, r * 2)
        val topLeft = Offset(center.x - r, center.y - r)
        // Square ends and no rounded caps, exactly like the mockup volume arc.
        drawArc(track, 135f, 270f, false, style = Stroke(arcWidth, cap = StrokeCap.Butt), topLeft = topLeft, size = arcSize)
        drawArc(active, 135f, 270f * pct / 100f, false, style = Stroke(arcWidth, cap = StrokeCap.Butt), topLeft = topLeft, size = arcSize)
        // The face touches the arc's inner edge: no artificial gap.
        val faceR = r - arcWidth / 2f
        drawCircle(face, faceR)
        drawCircle(active, faceR, style = Stroke(1.5.dp.toPx()))
        val ang = Math.toRadians((135f + 270f * pct / 100f).toDouble())
        val inner = faceR * 0.45f
        val outer = faceR - 8.dp.toPx()
        drawLine(
            active,
            Offset(center.x + inner * cos(ang).toFloat(), center.y + inner * sin(ang).toFloat()),
            Offset(center.x + outer * cos(ang).toFloat(), center.y + outer * sin(ang).toFloat()),
            strokeWidth = 4.dp.toPx(), cap = StrokeCap.Round,
        )
    }
}
