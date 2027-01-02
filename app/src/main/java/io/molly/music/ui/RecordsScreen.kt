package io.molly.music.ui
import io.molly.music.Nav
import io.molly.music.Screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import io.molly.music.R
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.data.Play
import io.molly.music.data.Store
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle as JTextStyle
import java.util.Locale

val ZhWeek = listOf("一", "二", "三", "四", "五", "六", "日")

fun weekLabels(weekStart: Int): List<String> = (0 until 7).map { ZhWeek[(weekStart - 1 + it) % 7] }

fun startOfWeek(d: LocalDate, weekStart: Int): LocalDate {
    val diff = (d.dayOfWeek.value - weekStart + 7) % 7
    return d.minusDays(diff.toLong())
}

fun fmtDur(sec: Int): String {
    val m = sec / 60
    val h = m / 60
    return if (h > 0) "${h} 小時 ${m % 60} 分" else "${m} 分"
}

fun fmtClock(sec: Int): String = "%d:%02d".format(sec / 60, sec % 60)

fun fmtShortDur(sec: Int): String {
    val m = sec / 60
    return "%d:%02d".format(m / 60, m % 60)
}

fun weekdayZh(d: LocalDate) = "（${ZhWeek[d.dayOfWeek.value - 1]}）"

@Composable
fun RecordsScreen(store: Store, nav: Nav) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    LaunchedEffect(Unit) { io.molly.music.capture.MediaListenerService.retryUnknownGenres() }
    val today = LocalDate.now()
    var selected by remember { mutableStateOf(today) }
    LaunchedEffect(nav.pickedDay) { nav.pickedDay?.let { selected = it; nav.pickedDay = null } }
    var genre by remember { mutableStateOf<String?>(null) }
    var tagTarget by remember { mutableStateOf<Play?>(null) }
    var deleteTarget by remember { mutableStateOf<Play?>(null) }
    var deleteDay by remember { mutableStateOf<LocalDate?>(null) }
    val v = store.version
    val dayPlays = remember(v, selected, store.skipSec, store.showSkipped) { store.playsOn(selected) }
    val weekStartDay = startOfWeek(selected, store.weekStart)
    val weekEnd = weekStartDay.plusDays(6)

    val hasAny = remember(v, store.skipSec, store.showSkipped) { store.visiblePlays().isNotEmpty() }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var listenerOn by remember { mutableStateOf(io.molly.music.capture.MediaListenerService.hasAccess(ctx)) }
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) listenerOn = io.molly.music.capture.MediaListenerService.hasAccess(ctx)
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        // 18:01 page 1: content padding 28 / 20, gap 12. The status bar already takes part of the 28.
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 10.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("MollyMusic", fontSize = 28.sp, fontWeight = FontWeight.Bold, color = P.ink, modifier = Modifier.weight(1f))
            Box(Modifier.size(44.dp).clickNoRipple { nav.push(Screen.Search) }, contentAlignment = Alignment.Center) {
                MmIcon(R.drawable.ic_mm_search, "搜索", P.ink, 24.dp)
            }
            Box(Modifier.size(44.dp).clickNoRipple { nav.push(Screen.RecordSettings) }, contentAlignment = Alignment.Center) {
                MmIcon(R.drawable.ic_mm_record_settings, "記錄設定", P.ink, 24.dp)
            }
        }
        if (!listenerOn) {
            // 18:01 page 36 MainNoPerm
            Column(Modifier.fillMaxSize().padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                DesignVinyl(96.dp)
                Spacer(Modifier.height(14.dp))
                Text("還不能記錄", color = P.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text("需要「通知使用權」才讀得到正在播的歌。\n開啟後回來就會自動記錄。", color = P.sub, fontSize = 14.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(14.dp))
                Box(Modifier.height(48.dp).clip(RoundedCornerShape(24.dp)).background(P.ink).clickNoRipple {
                    try { ctx.startActivity(android.content.Intent("android.settings.ACTION_NOTIFICATION_LISTENER_SETTINGS")) } catch (_: Exception) {}
                }.padding(horizontal = 28.dp), contentAlignment = Alignment.Center) {
                    Text("去開啟權限", color = P.onInk, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                }
            }
            return@Column
        }
        if (!hasAny) {
            // 18:01 page 33
            Column(Modifier.fillMaxSize().padding(bottom = 40.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                DesignVinyl(96.dp)
                Spacer(Modifier.height(14.dp))
                Text("還沒有播放記錄", color = P.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(14.dp))
                Text("播一首歌，這裡就會自動記下來。", color = P.sub, fontSize = 14.sp, lineHeight = 22.sp)
            }
            return@Column
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp).heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
            val title = if (weekStartDay.month == weekEnd.month) "${weekStartDay.year} 年 ${weekStartDay.monthValue} 月"
            else if (weekStartDay.year == weekEnd.year) "${weekStartDay.year} 年 ${weekStartDay.monthValue} 月 – ${weekEnd.monthValue} 月"
            else "${weekStartDay.year} 年 ${weekStartDay.monthValue} 月 – ${weekEnd.year} 年 ${weekEnd.monthValue} 月"
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = P.ink, modifier = Modifier.weight(1f).clickNoRipple { nav.calendarFor = selected })
            Box(Modifier.width(40.dp).height(44.dp).clickNoRipple { selected = selected.minusWeeks(1) }, contentAlignment = Alignment.Center) {
                Text("‹", fontSize = 22.sp, color = P.ink)
            }
            // 18:01: 「今天」 is plain text, not a pink pill.
            Box(Modifier.width(44.dp).height(44.dp).clickNoRipple { selected = today }, contentAlignment = Alignment.Center) {
                Text("今天", color = P.ink, fontSize = 14.sp)
            }
            Box(Modifier.width(40.dp).height(44.dp).clickNoRipple { selected = selected.plusWeeks(1) }, contentAlignment = Alignment.Center) {
                Text("›", fontSize = 22.sp, color = P.ink)
            }
        }
        Spacer(Modifier.height(12.dp))
        // 18:01: the date strip scrolls sideways; every day is a fixed 52 × 80 box, so the
        // selected day is never stretched to fill the screen width.
        val stripStart = weekStartDay.minusDays(14)
        val stripDays = 35
        val stripState = rememberLazyListState()
        LaunchedEffect(selected, store.weekStart) {
            val idx = java.time.temporal.ChronoUnit.DAYS.between(stripStart, selected).toInt()
            if (idx in 0 until stripDays) stripState.scrollToItem((idx - 1).coerceAtLeast(0))
        }
        LazyRow(
            state = stripState,
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            items(stripDays) { i ->
                val d = stripStart.plusDays(i.toLong())
                // 18:01: the year marker sits at the top of the strip, not centred.
                Row(verticalAlignment = Alignment.Top) {
                    if (i > 0 && d.dayOfYear == 1) {
                        Box(Modifier.padding(horizontal = 4.dp).width(2.dp).height(80.dp).background(P.ink))
                        Column(Modifier.padding(end = 4.dp)) {
                            Text("${d.year}", fontSize = 11.sp, color = P.ink, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
                            Text("${d.monthValue}月", fontSize = 11.sp, color = P.ink, fontWeight = FontWeight.Bold, lineHeight = 14.sp)
                        }
                    }
                    val sel = d == selected
                    val plays = store.playsOn(d)
                    val future = d.isAfter(today)
                    val sub = when {
                        plays.isEmpty() -> "–"
                        store.stripShows == "duration" -> fmtShortDur(plays.sumOf { it.listenedSec })
                        else -> "${plays.size}首"
                    }
                    Column(
                        Modifier.width(52.dp).height(80.dp).clip(RoundedCornerShape(18.dp))
                            .background(if (sel) P.ink else Color.Transparent)
                            .then(if (!sel && d == today) Modifier.border(2.dp, P.ink, RoundedCornerShape(18.dp)) else Modifier)
                            .combinedClickableSafe(
                                onClick = { selected = d; genre = null },
                                onLongClick = { if (plays.isNotEmpty()) deleteDay = d },
                            ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val fg = if (sel) P.onInk else if (future && plays.isEmpty()) P.sub else P.ink
                        Text(ZhWeek[d.dayOfWeek.value - 1], fontSize = 13.sp, color = fg, lineHeight = 17.sp)
                        Text("${d.dayOfMonth}", fontSize = 22.sp, fontWeight = FontWeight.Bold, color = fg, lineHeight = 28.sp)
                        Text(sub, fontSize = 11.sp, color = fg, lineHeight = 14.sp)
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        // Genre chips use the mockup's strong foreground outline. The edit button stays
        // pinned at the end instead of disappearing off the end of the horizontal list.
        val byGenre = dayPlays.flatMap { p -> store.displayGenres(p).map { g -> g to p } }
            .groupBy(keySelector = { it.first }, valueTransform = { it.second })
            .entries.sortedByDescending { it.value.size }
        Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill("全部 ${dayPlays.size}", genre == null, { genre = null }, hPad = 16.dp, borderColor = P.ink)
                byGenre.forEach { (g, list) ->
                    Pill("$g ${list.size}", genre == g, { genre = if (genre == g) null else g }, hPad = 16.dp, borderColor = P.ink)
                }
            }
            Spacer(Modifier.width(8.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, P.ink, CircleShape).clickNoRipple { nav.push(Screen.GenreGroups) },
                contentAlignment = Alignment.Center,
            ) { MmIcon(R.drawable.ic_mm_edit, "改標籤", P.ink, 22.dp) }
        }
        // Keep the card for a paused session too; it disappears only after leaving and re-entering.
        val np = io.molly.music.capture.NowPlaying
        if (np.active) {
            Spacer(Modifier.height(12.dp))
            NowPlayingCard { nav.push(Screen.NowPlaying) }
            // The card must not consume the list's own 4dp top gap below.
            Spacer(Modifier.height(4.dp))
        }
        val shown = if (genre == null) dayPlays else dayPlays.filter { genre in store.displayGenres(it) }
        if (shown.isEmpty()) {
            Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                Text("這天沒有記錄", color = P.sub, fontSize = 15.sp)
            }
        }
        Spacer(Modifier.height(4.dp))
        LazyColumn(Modifier.fillMaxSize().padding(horizontal = 20.dp), contentPadding = PaddingValues(bottom = 168.dp)) {
            items(shown, key = { it.id }) { p ->
                PlayRow(store, p, onTap = { tagTarget = p }, onLong = { deleteTarget = p })
            }
        }
    }
    deleteTarget?.let { p ->
        ConfirmDeleteDialog(
            title = "刪除這條記錄？",
            body = "${p.title} · ${p.artist}\n刪掉後無法復原。",
            confirm = "刪除",
            onDismiss = { deleteTarget = null },
        ) { store.deletePlay(p.id); deleteTarget = null }
    }
    deleteDay?.let { d ->
        val n = store.plays.count { Store.dayOf(it.startMs) == d }
        ConfirmDeleteDialog(
            title = "刪除 ${d.monthValue}/${d.dayOfMonth} 整天的記錄？",
            body = "這天的 $n 條記錄都會刪掉，無法復原。",
            confirm = "刪除整天",
            onDismiss = { deleteDay = null },
        ) { store.deleteDay(d); deleteDay = null }
    }
    tagTarget?.let { p -> GenrePickSheet(store, p) { tagTarget = null } }
}

@Composable
fun NowPlayingCard(onClick: () -> Unit) {
    val np = io.molly.music.capture.NowPlaying
    var tick by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) {
        while (true) {
            np.refreshFromController()
            kotlinx.coroutines.delay(500)
            tick++
        }
    }
    tick
    val frac = if (np.durationMs > 0) (np.positionNow().toFloat() / np.durationMs).coerceIn(0f, 1f) else 0f
    val cardShape = RoundedCornerShape(26.dp)
    Row(
        Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(cardShape)
            .background(Color(0xFF171315))
            .then(if (P.dark) Modifier.border(1.5.dp, Color(0xFFEFC3CA), cardShape) else Modifier)
            .clickNoRipple(onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PinkVinyl(56.dp, hole = Color(0xFF171315))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(if (np.playing) "播放中" else "已暫停 · 點入繼續", color = MmLightPink2, fontSize = 11.sp, fontWeight = FontWeight.Bold)
            Text(np.title, color = Color(0xFFFFF7F8), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
            Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF4A4245))) {
                if (frac > 0f) Box(Modifier.fillMaxWidth(frac).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFFEFC3CA)))
            }
        }
        MmIcon(io.molly.music.R.drawable.ic_mm_chevron_right, null, Color(0xFFEFC3CA), 22.dp)
    }
}

@Composable
fun PlayRow(store: Store, p: Play, onTap: () -> Unit = {}, onLong: () -> Unit = {}) {
    val t = java.time.Instant.ofEpochMilli(p.startMs).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
    val clock = "%02d:%02d".format(t.hour, t.minute)
    val art = remember(p.artPath) {
        p.artPath?.let { path ->
            runCatching { android.graphics.BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
        }
    }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp).combinedClickableSafe(onTap, onLong).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (art != null) {
            Box {
                androidx.compose.foundation.Image(
                    art, null,
                    Modifier.size(52.dp).clip(RoundedCornerShape(12.dp)),
                    contentScale = androidx.compose.ui.layout.ContentScale.Crop,
                )
                if (store.showPlayApp) {
                    Box(Modifier.align(Alignment.BottomEnd).offset(x = 4.dp, y = 4.dp)) { AppBadge(p.appLabel, p.app) }
                }
            }
        }
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (art == null && store.showPlayApp) { AppBadge(p.appLabel, p.app); Spacer(Modifier.width(6.dp)) }
                Text(
                    p.title, color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold, lineHeight = 22.5.sp,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            val details = buildList {
                if (store.showArtist && p.artist.isNotBlank()) add(p.artist)
                if (store.showGenre) addAll(store.displayGenres(p))
            }
            if (details.isNotEmpty()) {
                Text(
                    details.joinToString(" · "), color = P.sub, fontSize = 13.sp, lineHeight = 19.5.sp,
                    maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
                )
            }
            if (store.isSkipped(p)) Text("已跳過", color = P.danger, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(clock, color = P.ink, fontSize = 13.sp, lineHeight = 19.5.sp, maxLines = 1)
            if (store.showDuration) {
                Text("聽了 ${fmtClock(p.listenedSec)}", color = P.sub, fontSize = 12.sp, lineHeight = 18.sp, maxLines = 1)
            }
        }
    }
}

// ---------------- month calendar sheet (pages 2, 3) ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CalendarSheet(store: Store, initial: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var month by remember { mutableStateOf(YearMonth.from(initial)) }
    var durationMode by remember { mutableStateOf(false) }
    var calDelete by remember { mutableStateOf<LocalDate?>(null) }
    var selected by remember { mutableStateOf(initial) }
    val today = LocalDate.now()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card, dragHandle = { BottomSheetDefaults.DragHandle() }) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 18.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Row(Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(50)).border(1.dp, P.chipBorder, RoundedCornerShape(50)).padding(4.dp)) {
                listOf("首數" to false, "聆聽時長" to true).forEach { (label, dur) ->
                    val sel = durationMode == dur
                    Box(Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(50)).background(if (sel) P.ink else Color.Transparent).clickNoRipple { durationMode = dur }, contentAlignment = Alignment.Center) {
                        Text(label, color = if (sel) P.onInk else P.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Icon(Icons.Outlined.ChevronLeft, "上個月", tint = P.ink, modifier = Modifier.size(30.dp).clickNoRipple { month = month.minusMonths(1) })
                Text("${month.year} 年 ${month.monthValue} 月", Modifier.weight(1f), textAlign = TextAlign.Center, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = P.ink)
                Icon(Icons.Outlined.ChevronRight, "下個月", tint = P.ink, modifier = Modifier.size(30.dp).clickNoRipple { month = month.plusMonths(1) })
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                weekLabels(store.weekStart).forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, color = P.sub, fontSize = 14.sp) }
            }
            Spacer(Modifier.height(8.dp))
            val first = month.atDay(1)
            val lead = (first.dayOfWeek.value - store.weekStart + 7) % 7
            val days = month.lengthOfMonth()
            val values = (1..days).associateWith { d ->
                val list = store.playsOn(month.atDay(d))
                if (durationMode) list.sumOf { it.listenedSec } else list.size
            }
            val maxV = (values.values.maxOrNull() ?: 0).coerceAtLeast(1)
            val cells = lead + days
            val rows = (cells + 6) / 7
            for (r in 0 until rows) {
                Row(Modifier.fillMaxWidth().padding(vertical = 2.dp)) {
                    for (c in 0 until 7) {
                        val idx = r * 7 + c - lead + 1
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                            if (idx in 1..days) {
                                val d = month.atDay(idx)
                                val v = values[idx] ?: 0
                                val frac = if (v == 0) 0f else 0.25f + 0.75f * v / maxV
                                val isToday = d == today
                                Column(
                                    Modifier.padding(horizontal = 2.dp).fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
                                        .background(if (v == 0) Color.Transparent else P.pink.copy(alpha = frac))
                                        .then(if (isToday) Modifier.border(2.dp, P.ink, RoundedCornerShape(16.dp)) else Modifier)
                                        .combinedClickableSafe(
                                            onClick = { selected = d; onPick(d) },
                                            onLongClick = { if (store.plays.any { Store.dayOf(it.startMs) == d }) calDelete = d },
                                        ),
                                    horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center
                                ) {
                                    Text("$idx", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = P.ink)
                                    if (v > 0) Text(if (durationMode) fmtShortDur(v) else "$v", fontSize = 11.sp, color = P.ink.copy(alpha = 0.75f))
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            val withData = values.filter { it.value > 0 }
            if (withData.size <= 1) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, P.chipBorder, RoundedCornerShape(18.dp)).padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(if (withData.isEmpty()) "本月還沒有記錄" else "本月只有 1 天有記錄", color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(4.dp))
                    Text("再記一天，就能比較最多和最少", color = P.sub, fontSize = 13.sp)
                }
            } else Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val mx = withData.maxByOrNull { it.value }
                val mn = withData.minByOrNull { it.value }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(P.ink).padding(16.dp)) {
                    Text(if (mx != null) "最多 · ${month.monthValue}/${mx.key}${weekdayZh(month.atDay(mx.key))}" else "最多", color = P.onInk.copy(alpha = 0.8f), fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(if (mx == null) "–" else if (durationMode) fmtDur(mx.value) else "${mx.value} 首", color = P.onInk, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
                Column(Modifier.weight(1f).clip(RoundedCornerShape(18.dp)).background(P.pinkSoft).padding(16.dp)) {
                    Text(if (mn != null) "最少 · ${month.monthValue}/${mn.key}${weekdayZh(month.atDay(mn.key))}" else "最少", color = P.sub, fontSize = 13.sp)
                    Spacer(Modifier.height(6.dp))
                    Text(if (mn == null) "–" else if (durationMode) fmtDur(mn.value) else "${mn.value} 首", color = P.ink, fontSize = 26.sp, fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(14.dp))
            OutlineButton("回到今日", { selected = today; month = YearMonth.from(today); onPick(today) })
        }
    }
    calDelete?.let { d ->
        val n = store.plays.count { Store.dayOf(it.startMs) == d }
        ConfirmDeleteDialog(
            title = "刪除 ${d.monthValue}/${d.dayOfMonth} 整天的記錄？",
            body = "這天的 $n 條記錄都會刪掉，無法復原。",
            confirm = "刪除整天",
            onDismiss = { calDelete = null },
        ) { store.deleteDay(d); calDelete = null }
    }
}
