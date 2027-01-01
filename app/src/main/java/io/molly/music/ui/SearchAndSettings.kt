package io.molly.music.ui
import io.molly.music.Nav
import io.molly.music.Screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.data.Store

@Composable
fun SearchScreen(store: Store, nav: Nav) {
    var q by remember { mutableStateOf("") }
    var fieldFocused by remember { mutableStateOf(false) }
    var genre by remember { mutableStateOf<String?>(null) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val v = store.version
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("搜索", { if (q.isNotBlank()) store.addRecent(q); nav.pop() })
        Box(
            Modifier.padding(horizontal = 20.dp).fillMaxWidth().height(60.dp).clip(RoundedCornerShape(50))
                .border(if (fieldFocused) 1.5.dp else 1.dp, if (fieldFocused) P.ink else P.chipBorder, RoundedCornerShape(50)).padding(horizontal = 22.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (q.isEmpty()) Text("歌名、歌手、專輯", color = P.faint, fontSize = 17.sp)
            BasicTextField(
                value = q, onValueChange = { q = it; genre = null }, singleLine = true,
                textStyle = TextStyle(color = P.ink, fontSize = 17.sp), cursorBrush = SolidColor(P.ink),
                modifier = Modifier.fillMaxWidth().focusRequester(focus).onFocusChanged { fieldFocused = it.isFocused }
            )
        }
        if (q.isBlank()) {
            Spacer(Modifier.height(22.dp))
            SectionLabel("最近搜過", Modifier.padding(horizontal = 22.dp))
            Spacer(Modifier.height(10.dp))
            Row(Modifier.padding(horizontal = 22.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                store.recentSearches.forEach { r -> SmallPill(r, { q = r }) }
            }
            if (store.recentSearches.isEmpty()) Text("未有搜尋記錄", color = P.faint, fontSize = 14.sp, modifier = Modifier.padding(horizontal = 22.dp))
        } else {
            val needle = q.trim().lowercase()
            val matched = remember(v, needle, store.skipSec, store.showSkipped) {
                store.visiblePlays().filter {
                    it.title.lowercase().contains(needle) || it.artist.lowercase().contains(needle) || it.album.lowercase().contains(needle)
                }
            }
            data class Group(val title: String, val artist: String, val genre: String, val count: Int)
            val groups = matched.groupBy { it.title + "\u0000" + it.artist }.map { (_, l) -> Group(l[0].title, l[0].artist, l[0].genre, l.size) }.sortedByDescending { it.count }
            val byGenre = groups.groupBy { it.genre.ifBlank { "Unknown" } }.entries.sortedByDescending { it.value.size }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.padding(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Pill("全部 ${groups.size}", genre == null, { genre = null })
                byGenre.forEach { (g, l) -> Pill("$g ${l.size}", genre == g, { genre = g }) }
            }
            Spacer(Modifier.height(8.dp))
            val shown = if (genre == null) groups else groups.filter { it.genre.ifBlank { "Unknown" } == genre }
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                if (shown.isEmpty()) Text("找不到相關記錄", color = P.sub, fontSize = 15.sp, modifier = Modifier.padding(top = 30.dp))
                shown.forEach { g ->
                    Row(Modifier.fillMaxWidth().clickNoRipple { store.addRecent(q) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(g.title, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                            Spacer(Modifier.height(4.dp))
                            Text("${g.artist} · ${g.genre.ifBlank { "Unknown" }}", color = P.sub, fontSize = 13.sp)
                        }
                        Text("聽過 ${g.count} 次", color = P.sub, fontSize = 13.sp)
                    }
                    HairLine()
                }
            }
        }
    }
}

@Composable
fun RecordSettingsScreen(store: Store, nav: Nav) {
    var confirmHidden by remember { mutableStateOf(false) }
    var confirmSkipped by remember { mutableStateOf(false) }
    val v = store.version
    v
    var weekDialog by remember { mutableStateOf(false) }
    var showDialog by remember { mutableStateOf(false) }
    // Preview uses her own latest record. With no records yet it shows labels only, never a sample song.
    val latest = remember(v, store.skipSec, store.showSkipped) { store.visiblePlays().maxByOrNull { it.startMs } }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("記錄設定", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("每條記錄顯示什麼", color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(2.dp, P.ink, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(Modifier.weight(1f)) {
                    if (latest == null) {
                        Text("還沒有記錄", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text("播過歌之後，這裡會用你最近一條記錄預覽。", color = P.sub, fontSize = 12.sp)
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            if (store.showPlayApp) { AppBadge(latest.appLabel, latest.app); Spacer(Modifier.width(6.dp)) }
                            Text(latest.title, color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                        if (store.showArtist && latest.artist.isNotBlank()) Text(latest.artist, color = P.sub, fontSize = 13.sp)
                        val g = latest.genre.ifBlank { "Unknown" }
                        val third = when {
                            store.showGenre && store.showDuration -> "$g · 聽了 ${fmtClock(latest.listenedSec)}"
                            store.showGenre -> g
                            store.showDuration -> "聽了 ${fmtClock(latest.listenedSec)}"
                            else -> ""
                        }
                        if (third.isNotEmpty()) Text(third, color = P.sub, fontSize = 12.sp)
                    }
                }
                if (latest != null) {
                    val t = java.time.Instant.ofEpochMilli(latest.startMs).atZone(java.time.ZoneId.systemDefault()).toLocalTime()
                    Text("%02d:%02d".format(t.hour, t.minute), color = P.sub, fontSize = 12.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                CheckChip("歌手", store.showArtist) { store.showArtist = !store.showArtist; store.touch() }
                CheckChip("曲風", store.showGenre) { store.showGenre = !store.showGenre; store.touch() }
                CheckChip("時長", store.showDuration) { store.showDuration = !store.showDuration; store.touch() }
                CheckChip("播放 app", store.showPlayApp) { store.showPlayApp = !store.showPlayApp; store.touch() }
            }
            // Molly asked for this option; it is not in the mockup. Only shown while 「播放 app」 is selected.
            if (store.showPlayApp) SettingsGroup {
                Text("播放 app 圖示樣式", color = P.ink, fontSize = 15.sp, modifier = Modifier.padding(top = 10.dp, bottom = 6.dp))
                BadgeStyleRow(store, "launcher", "App 桌面圖示")
                BadgeStyleRow(store, "notification", "App 通知白色圖示")
                Spacer(Modifier.height(6.dp))
            }
            Text("日曆", color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            SettingsGroup {
                GroupRow("一週從哪天開始", "星期${ZhWeek[store.weekStart - 1]}") { weekDialog = true }
                GroupRow("日期下面顯示", if (store.stripShows == "duration") "聆聽時長" else "首數") { showDialog = true }
            }
            Text("記什麼", color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 4.dp))
            SettingsGroup {
                Column(Modifier.padding(vertical = 8.dp)) {
                    Row(Modifier.fillMaxWidth()) {
                        Text("聽多久才不算跳過", color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        Text(if (store.skipSec == 0) "0 秒" else if (store.skipSec >= 60 && store.skipSec % 60 == 0) "${store.skipSec / 60} 分鐘" else "${store.skipSec} 秒", color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                    Slider(
                        value = store.skipSec.toFloat(),
                        onValueChange = { store.skipSec = (Math.round(it / 5f) * 5).coerceIn(0, 120); store.scheduleSave() },
                        onValueChangeFinished = { store.touch() },
                        valueRange = 0f..120f,
                        colors = SliderDefaults.colors(thumbColor = P.ink, activeTrackColor = P.ink, inactiveTrackColor = P.line)
                    )
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("顯示已跳過歌曲", color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    MollySwitch(store.showSkipped) { store.showSkipped = it; store.touch() }
                }
                val hidden = store.apps.count { !it.included }
                GroupRow("哪些 app 放進記錄", "已隱藏 ${hidden} 個") { nav.push(Screen.AppList) }
                Spacer(Modifier.height(10.dp))
                OutlineButton("清除隱藏 app 的儲存記錄", { confirmHidden = true }, color = P.danger)
                Spacer(Modifier.height(8.dp))
                OutlineButton("清除已跳過的記錄", { confirmSkipped = true }, color = P.danger)
            }
            Spacer(Modifier.height(24.dp))
        }
    }
    if (weekDialog) ChoiceDialog("一週從哪天開始", (1..7).map { "星期${ZhWeek[it - 1]}" }, store.weekStart - 1, { weekDialog = false }) {
        store.weekStart = it + 1; store.touch(); weekDialog = false
    }
    if (showDialog) ChoiceDialog("日期下面顯示", listOf("首數", "聆聽時長"), if (store.stripShows == "duration") 1 else 0, { showDialog = false }) {
        store.stripShows = if (it == 1) "duration" else "count"; store.touch(); showDialog = false
    }
    if (confirmHidden) {
        val names = store.apps.filter { !it.included }.joinToString("、") { it.label }
        ConfirmDeleteDialog(
            "清除隱藏 app 的記錄？",
            "已隱藏的 ${names.ifBlank { "app" }} 之前存下的記錄會全部刪掉，其他 app 不受影響。",
            "清除",
            { confirmHidden = false },
        ) { store.deleteHiddenAppRecords(); confirmHidden = false }
    }
    if (confirmSkipped) {
        ConfirmDeleteDialog(
            "清除已跳過的記錄？",
            "聽不到 ${store.skipSec} 秒的記錄會刪掉，無法復原。",
            "清除",
            { confirmSkipped = false },
        ) { store.deleteSkippedRecords(); confirmSkipped = false }
    }
}

@Composable
fun CheckChip(label: String, checked: Boolean, onClick: () -> Unit) {
    Box(
        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp))
            .background(if (checked) P.ink else Color.Transparent)
            .border(1.5.dp, P.ink, RoundedCornerShape(22.dp))
            .clickNoRipple(onClick).padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (checked) "✓ $label" else label, color = if (checked) P.onInk else P.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
fun BadgeStyleRow(store: Store, style: String, label: String) {
    val sel = store.appBadgeStyle == style
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickNoRipple { store.appBadgeStyle = style; store.touch() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BadgeSample(store, style)
        Spacer(Modifier.width(12.dp))
        Text(label, color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        RadioDot(sel)
    }
}

/** Sample badge for the chooser, using a real app she has played from when there is one. */
@Composable
fun BadgeSample(store: Store, style: String) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val app = store.apps.firstOrNull()
    val pkg = app?.pkg ?: "sample"
    val label = app?.label ?: "A"
    val shape = RoundedCornerShape(6.dp)
    if (style == "notification") {
        val glyph = remember(pkg) { io.molly.music.data.AppIcons.loadNotificationBitmap(ctx, pkg)?.let { io.molly.music.data.AppIcons.toWhite(it) } }
        Box(Modifier.size(24.dp).clip(shape).background(Color(badgeColor(pkg))), contentAlignment = Alignment.Center) {
            if (glyph != null) androidx.compose.foundation.Image(glyph.asImageBitmap(), null, Modifier.size(16.dp))
            else Text(label.take(1).uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    } else {
        val icon = remember(pkg) { if (app != null) io.molly.music.data.AppIcons.loadBitmap(ctx, pkg) else null }
        if (icon != null) androidx.compose.foundation.Image(icon.asImageBitmap(), null, Modifier.size(24.dp).clip(shape), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Box(Modifier.size(24.dp).clip(shape).background(Color(badgeColor(pkg))), contentAlignment = Alignment.Center) {
            Text(label.take(1).uppercase(), color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun SettingsGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(1.5.dp, Color(0xFFA39DA0), RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 4.dp),
        content = content,
    )
}

@Composable
fun GroupRow(title: String, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickNoRipple(onClick), verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text("$value ›", color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
fun SettingRow(title: String, sub: String?, value: String?, onClick: (() -> Unit)?) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickNoRipple(onClick) else Modifier).padding(vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) { Spacer(Modifier.height(3.dp)); Text(sub, color = P.sub, fontSize = 13.sp) }
        }
        if (value != null) Text(value, color = P.sub, fontSize = 15.sp)
        if (onClick != null) { Spacer(Modifier.width(6.dp)); Chevron() }
    }
}

@Composable
fun ToggleRow(title: String, sub: String?, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) { Spacer(Modifier.height(3.dp)); Text(sub, color = P.sub, fontSize = 13.sp) }
        }
        MollySwitch(checked, onChange)
    }
}

@Composable
fun ChoiceDialog(title: String, options: List<String>, selected: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.card,
        title = { Text(title, color = P.ink, fontWeight = FontWeight.Bold) },
        text = {
            Column {
                options.forEachIndexed { i, o ->
                    Row(Modifier.fillMaxWidth().clickNoRipple { onPick(i) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(o, color = P.ink, fontSize = 16.sp, modifier = Modifier.weight(1f))
                        RadioDot(i == selected)
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("取消", color = P.ink) } }
    )
}

@Composable
fun AppListScreen(store: Store, nav: Nav) {
    val v = store.version
    v
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("放進記錄的 app", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
            Text("有媒體通知的 app 會自動出現在這裡。關掉就不顯示在記錄裡。", color = P.sub, fontSize = 14.sp)
            Spacer(Modifier.height(10.dp))
            if (store.apps.isEmpty()) Text("還未見到有媒體通知的 app", color = P.faint, fontSize = 14.sp, modifier = Modifier.padding(top = 20.dp))
            store.apps.forEachIndexed { i, a ->
                Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(a.label, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    MollySwitch(a.included) { a.included = it; store.touch() }
                }
                if (i < store.apps.size - 1) HairLine()
            }
        }
    }
}
