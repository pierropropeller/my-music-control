package io.molly.music.ui
import kotlin.math.roundToInt
import io.molly.music.Nav
import io.molly.music.Screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.drawBehind
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.data.Scene
import io.molly.music.data.Slot
import io.molly.music.data.Store
import io.molly.music.data.MutePlace
import io.molly.music.scene.DeviceInfo

val SceneIcons = listOf("home", "headphones", "bag", "moon", "car", "music")

fun fmtMin(m: Int) = "%d:%02d".format(m / 60, m % 60)

fun slotTimeText(s: Slot): String {
    if (s.startMin < 0 || s.endMin < 0) return "選時間"
    return if (s.endMin <= s.startMin) "${fmtMin(s.startMin)} – 翌日 ${fmtMin(s.endMin)}" else "${fmtMin(s.startMin)} – ${fmtMin(s.endMin)}"
}

fun sceneSummary(store: Store, s: Scene): Pair<String, String> {
    val timed = s.slots.filter { !it.allDay && it.startMin >= 0 }
    val l2 = if (timed.isNotEmpty() && timed.size == s.slots.size) {
        val days = timed.flatMap { it.days }.toSet()
        val prefix = when {
            days == setOf(1, 2, 3, 4, 5) -> "平日 "
            days.size == 7 -> "每日 "
            else -> days.sorted().joinToString("") { ZhWeek[it - 1] } + " "
        }
        prefix + timed.joinToString("、") { fmtMin(it.startMin) }
    } else "全時段"
    val parts = mutableListOf<String>()
    if (s.wifi.size == 1) parts.add(s.wifi[0]) else if (s.wifi.size > 1) parts.add("Wi‑Fi ${s.wifi.size} 個")
    s.deviceNames().takeIf { it.isNotEmpty() }?.let { parts.add(it.joinToString("、")) }
    if (parts.isEmpty()) {
        val pl = s.slots.firstOrNull()?.playlistId?.let { store.playlist(it)?.name }
        if (pl != null) parts.add(pl)
    } else if (s.wifi.size <= 1 && s.device == null) {
        s.slots.firstOrNull()?.playlistId?.let { id -> store.playlist(id)?.name?.let { parts.add("→ $it") } }
    } else if (s.wifi.isEmpty() && s.device != null) {
        s.slots.firstOrNull()?.playlistId?.let { id -> store.playlist(id)?.name?.let { parts[parts.size - 1] = "${s.device} → $it" } }
    }
    if (parts.isEmpty()) parts.add("未設置Wi-Fi及裝置")
    return l2 to parts.joinToString(" · ")
}

@Composable
fun ScenesScreen(store: Store, nav: Nav) {
    val v = store.version
    v
    var showDisabled by remember { mutableStateOf(false) }
    val enabled = store.scenes.filter { it.enabled }
    val disabled = store.scenes.filter { !it.enabled }
    val shown = if (showDisabled) disabled else enabled
    val drag = rememberDragState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            // The page title and tabs stay pinned; only the cards scroll.
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
                Text("場景", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = P.ink, modifier = Modifier.padding(top = 12.dp, bottom = 12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Pill("啟用中 ${enabled.size}", !showDisabled, { showDisabled = false }, borderColor = P.ink)
                    Pill("已停用 ${disabled.size}", showDisabled, { showDisabled = true }, borderColor = P.ink)
                }
                Spacer(Modifier.height(14.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
                val empty = store.scenes.isEmpty()
                // Mute is a real final grid cell, but never receives either reorder modifier.
                val gridSize = when {
                    showDisabled -> shown.size
                    empty -> 2 // empty-state slot + fixed mute card
                    else -> shown.size + 1
                }
                (0 until gridSize).chunked(2).forEach { row ->
                    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { slot ->
                            when {
                                empty && slot == 0 -> {
                                    Box(Modifier.weight(1f)) { EmptySceneSlot { nav.push(Screen.EditScene(null)) } }
                                }
                                !showDisabled && slot == gridSize - 1 -> {
                                    Box(Modifier.weight(1f)) { MuteSummaryCard(store, nav) }
                                }
                                else -> {
                                    val sc = shown[slot]
                                    val cellW = with(density) { 170.dp.toPx() }
                                    val cellH = with(density) { 200.dp.toPx() }
                                    Box(
                                        Modifier.weight(1f)
                                            .reorderSlot(sc.id, slot, drag, cellW, cellH, cols = 2)
                                            .longPressReorder(sc.id, slot, shown.size, drag, cellW, cellH, cols = 2) { from, to ->
                                                store.moveScene(shown[from].id, shown[to].id)
                                            }
                                    ) { SceneCard(store, sc, nav) }
                                }
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
                Spacer(Modifier.height(220.dp))
            }
        }
        AddFab({ nav.push(Screen.EditScene(null)) }, Modifier.align(Alignment.BottomEnd).padding(end = 20.dp, bottom = 128.dp))
        SceneProgressBar(store, Modifier.align(Alignment.BottomCenter).padding(bottom = 204.dp))
    }
}

@Composable
fun MuteSummaryCard(store: Store, nav: Nav) {
    fun label(mode: String) = when (mode) {
        "dnd" -> "DND"
        "media" -> "只禁媒體"
        "ringer" -> "只禁鈴聲"
        else -> "不靜音"
    }
    val fg = if (P.dark) MmOffWhite else Color.White
    val sub = if (P.dark) MmLightPink2 else Color(0xFFD0C6C8)
    Column(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp))
            .background(if (P.dark) MmDarkPink else MmBlack2)
            .clickNoRipple { nav.push(Screen.MuteAll) }.padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        MmIcon(io.molly.music.R.drawable.ic_mm_mute, null, fg, 26.dp)
        Column {
            Text("靜音", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text("全局：${label(store.muteAlwaysMode)}", color = sub, fontSize = 12.sp)
            store.mutePlaces.firstOrNull()?.let {
                Text("${it.name}：${label(it.mode)}", color = sub, fontSize = 12.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun SceneProgressBar(store: Store, modifier: Modifier = Modifier) {
    val id = io.molly.music.scene.SceneRunState.sceneId ?: return
    val token = io.molly.music.scene.SceneRunState.runToken
    val phase = io.molly.music.scene.SceneRunState.phase
    val device = io.molly.music.scene.SceneRunState.device
    val pl = io.molly.music.scene.SceneRunState.playlist
    val scene = store.scenes.firstOrNull { it.id == id }
    LaunchedEffect(id, token) {
        kotlinx.coroutines.delay(2_000)
        if (io.molly.music.scene.SceneRunState.sceneId == id && io.molly.music.scene.SceneRunState.runToken == token) {
            io.molly.music.scene.SceneRunState.sceneId = null
        }
    }
    Row(
        modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xFF161617)).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            when (phase) {
                "connecting" -> {
                    Text("正在連接 $device…", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("連上就打開「$pl」", color = Color(0xFFD0C6C8), fontSize = 12.sp)
                }
                "failed" -> {
                    Text("連不上 $device", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text("確認喇叭開著、在附近", color = Color(0xFFD0C6C8), fontSize = 12.sp)
                }
                else -> {
                    Text(if (device.isBlank()) "正在打開「$pl」" else "已連上 $device", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    if (device.isNotBlank()) Text("正在打開「$pl」", color = Color(0xFFD0C6C8), fontSize = 12.sp)
                }
            }
        }
        if (phase == "failed" && scene != null) {
            Box(Modifier.clip(RoundedCornerShape(50)).background(Color.White).clickNoRipple {
                io.molly.music.scene.SceneRunner.execute(io.molly.music.MollyApp.instance, scene)
            }.padding(horizontal = 14.dp, vertical = 8.dp)) {
                Text("重試", color = Color(0xFF161617), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            }
        } else if (phase != "connecting") {
            Text("✓", color = Color.White, fontSize = 18.sp, modifier = Modifier.clickNoRipple { io.molly.music.scene.SceneRunState.sceneId = null })
        }
    }
}

@Composable
fun EmptySceneSlot(onClick: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp))
            .dashedBorder(2.dp, Color(0xFFA39DA0), 24.dp)
            .clickNoRipple(onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("還沒有場景", color = P.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
        Text("點右下角 ＋", color = P.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
        Text("新增第一個", color = P.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
    }
}

@Composable
fun AddPlaceSlot(store: Store) {
    var add by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(RoundedCornerShape(24.dp))
            .dashedBorder(2.dp, Color(0xFFA39DA0), 24.dp)
            .clickNoRipple { add = true }
            .padding(14.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("＋ 加一個地點", color = P.sub, fontSize = 14.sp, textAlign = TextAlign.Center)
    }
    if (add) {
        WifiSheet(store, emptyList(), single = false, onDone = { picked ->
            val nets = picked.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val ssid = nets.firstOrNull()
            if (ssid != null) {
                val name = if (nets.size == 1) (if (ssid == "Office-HK") "公司" else ssid) else ssid
                store.mutePlaces.add(MutePlace(store.newId(), name, ssid, "dnd", 1, true, nets.toMutableList()))
                store.touch()
            }
            add = false
        }, onDismiss = { add = false })
    }
}

@Composable
private fun CardShell(enabled: Boolean, onClick: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val shape = RoundedCornerShape(24.dp)
    Column(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(shape)
            .background(if (enabled) P.ink else Color.Transparent)
            .border(2.dp, P.ink, shape)
            .clickNoRipple(onClick).padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
        content = content
    )
}

@Composable
fun AllDayMuteCard(store: Store, nav: Nav) {
    val on = store.muteEnabled
    val fg = if (on) P.onInk else P.ink
    val sub = if (on) P.onInk.copy(alpha = 0.72f) else P.sub
    CardShell(on, { nav.push(Screen.MuteAll) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MmIcon(io.molly.music.R.drawable.ic_mm_mute, null, fg, 26.dp)
            Spacer(Modifier.weight(1f))
            CardToggle(on, on) {
                store.muteEnabled = it
                if (it) warnIfNoDnd()
                store.touch()
                io.molly.music.scene.SceneMonitorService.startIfNeeded(io.molly.music.MollyApp.instance)
            }
        }
        Column {
            Text("全天", color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            val mode = if (store.muteAlwaysMode == "dnd") "DND" else "只關媒體"
            val ringer = if (store.muteAlwaysMode == "dnd") "鈴聲也關" else if (store.muteKeepRinger) "鈴聲照響" else "鈴聲也關"
            Text(mode, color = sub, fontSize = 12.sp, lineHeight = 19.sp)
            Text(ringer, color = sub, fontSize = 12.sp, lineHeight = 19.sp)
        }
    }
}

@Composable
fun PlaceMuteCard(store: Store, place: MutePlace, nav: Nav) {
    val on = place.enabled
    val fg = if (on) P.onInk else P.ink
    val sub = if (on) P.onInk.copy(alpha = 0.72f) else P.sub
    CardShell(on, { nav.push(Screen.MutePlace(place.id)) }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            MmIcon(io.molly.music.R.drawable.ic_mm_mute, null, fg, 26.dp)
            Spacer(Modifier.weight(1f))
            CardToggle(on, on) {
                place.enabled = it
                if (it) warnIfNoDnd()
                store.touch()
                io.molly.music.scene.SceneMonitorService.startIfNeeded(io.molly.music.MollyApp.instance)
            }
        }
        Column {
            Text(place.name, color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(if (place.mode == "dnd") "DND" else "只關媒體", color = sub, fontSize = 12.sp, lineHeight = 19.sp)
            Text(place.networks().joinToString("、"), color = sub, fontSize = 12.sp, lineHeight = 19.sp, maxLines = 1)
        }
    }
}

fun warnIfNoDnd() {
    val app = io.molly.music.MollyApp.instance
    val nm = app.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
    if (!nm.isNotificationPolicyAccessGranted) android.widget.Toast.makeText(app,
        io.molly.music.scene.SceneMonitorService.DND_ACCESS_MESSAGE, android.widget.Toast.LENGTH_LONG).show()
}

@Composable
fun SceneCard(store: Store, s: Scene, nav: Nav) {
    val (l2, l3) = sceneSummary(store, s)
    val covers = s.slots.mapNotNull { sl -> store.playlist(sl.playlistId)?.coverPath }.distinct()
    val shape = RoundedCornerShape(24.dp)
    Box(
        Modifier.fillMaxWidth().aspectRatio(1f).clip(shape).clickNoRipple { nav.push(Screen.EditScene(s.id)) }
    ) {
        if (covers.isNotEmpty()) {
            SceneCoverFill(covers)
            Box(Modifier.fillMaxSize().background(Color(0x99000000)))
        } else {
            val cardBg = if (s.enabled) (if (P.dark) MmDarkPink else P.ink) else Color.Transparent
            Box(
                Modifier.fillMaxSize().background(cardBg)
                    .then(if (s.enabled) Modifier else Modifier.border(2.dp, P.ink, shape))
            )
        }
        val fg = if (covers.isNotEmpty() || s.enabled) MmOffWhite else P.ink
        val sub = if (P.dark && covers.isEmpty() && s.enabled) MmLightPink2 else fg.copy(alpha = 0.78f)
        val playBg = if (P.dark) MmLightPink2 else Color.White.copy(alpha = 0.92f)
        val playFg = if (P.dark) MmDarkPink else MmBlack2
        Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.SpaceBetween) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (covers.isEmpty()) MmIcon(sceneIconRes(s.icon), null, fg, 26.dp)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(40.dp).clip(androidx.compose.foundation.shape.CircleShape).background(playBg)
                        .clickNoRipple { io.molly.music.scene.SceneRunner.execute(io.molly.music.MollyApp.instance, s) },
                    contentAlignment = Alignment.Center,
                ) { MmIcon(io.molly.music.R.drawable.ic_mm_play, "播放場景", playFg, 18.dp) }
            }
            Column {
                Text(s.name, color = fg, fontSize = 18.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text(l2, color = sub, fontSize = 12.sp, lineHeight = 19.sp, maxLines = 1)
                Text(l3, color = sub, fontSize = 12.sp, lineHeight = 19.sp, maxLines = 1)
            }
        }
    }
}

@Composable
fun SceneCoverFill(covers: List<String>) {
    val bitmaps = covers.mapNotNull { rememberCover(it) }
    if (bitmaps.isEmpty()) {
        Box(Modifier.fillMaxSize().background(Color(0xFF161617)))
        return
    }
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxSize()) {
        val pattern = when (bitmaps.size) {
            1 -> listOf(0)
            2 -> listOf(0, 1, 1, 0)
            else -> listOf(0, 1, 2, 0)
        }
        if (bitmaps.size == 1) {
            androidx.compose.foundation.Image(bitmaps[0], null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        } else {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverCell(bitmaps[pattern[0] % bitmaps.size], Modifier.weight(1f).fillMaxHeight())
                    CoverCell(bitmaps[pattern[1] % bitmaps.size], Modifier.weight(1f).fillMaxHeight())
                }
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    CoverCell(bitmaps[pattern[2] % bitmaps.size], Modifier.weight(1f).fillMaxHeight())
                    CoverCell(bitmaps[pattern[3] % bitmaps.size], Modifier.weight(1f).fillMaxHeight())
                }
            }
        }
    }
}

@Composable
private fun CoverCell(bmp: androidx.compose.ui.graphics.ImageBitmap, modifier: Modifier) {
    androidx.compose.foundation.Image(bmp, null, modifier, contentScale = androidx.compose.ui.layout.ContentScale.Crop)
}

@Composable
fun CardToggle(checked: Boolean, cardOn: Boolean, onChange: (Boolean) -> Unit) {
    // On an enabled card the colours are the card's inverted pair, so dark mode flips with the card.
    val fg = if (cardOn) P.onInk else P.ink
    Box(
        Modifier.size(46.dp, 26.dp).clip(RoundedCornerShape(50)).background(if (checked) fg else Color.Transparent)
            .border(1.5.dp, fg, RoundedCornerShape(50)).clickNoRipple { onChange(!checked) }.padding(3.dp)
    ) {
        Box(
            Modifier.align(if (checked) Alignment.CenterEnd else Alignment.CenterStart).size(20.dp).clip(CircleShape)
                .background(if (checked) P.ink else Color.Transparent)
                .border(if (checked) 0.dp else 2.dp, if (checked) Color.Transparent else fg, CircleShape)
        )
    }
}

/** Dashed rounded outline, as on the empty 「還沒有場景」 card in mockup page 32. */
fun Modifier.dashedBorder(width: androidx.compose.ui.unit.Dp, color: Color, radius: androidx.compose.ui.unit.Dp): Modifier =
    this.drawBehind {
        val w = width.toPx()
        val inset = w / 2
        drawRoundRect(
            color = color,
            topLeft = androidx.compose.ui.geometry.Offset(inset, inset),
            size = androidx.compose.ui.geometry.Size(size.width - w, size.height - w),
            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius.toPx(), radius.toPx()),
            style = androidx.compose.ui.graphics.drawscope.Stroke(
                width = w,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx()), 0f),
            ),
        )
    }
