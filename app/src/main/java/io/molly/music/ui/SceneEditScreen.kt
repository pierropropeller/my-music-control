package io.molly.music.ui
import io.molly.music.Nav
import io.molly.music.Screen

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import io.molly.music.data.Scene
import io.molly.music.data.Slot
import io.molly.music.data.Store
import io.molly.music.scene.DeviceInfo

private fun copyScene(s: Scene) = s.copy(
    wifi = s.wifi.toMutableList(),
    devices = s.deviceNames().toMutableList(),
    slots = s.slots.map { it.copy(days = it.days.toMutableSet()) }.toMutableList()
)

/** minutes ranges of a slot within a week, for overlap checks. day 1..7 */
private fun ranges(slot: Slot): List<Pair<Int, Int>> {
    if (slot.allDay) return slot.days.map { d -> (d - 1) * 1440 to d * 1440 }
    if (slot.startMin < 0 || slot.endMin < 0) return emptyList()
    val len = if (slot.endMin <= slot.startMin) slot.endMin + 1440 - slot.startMin else slot.endMin - slot.startMin
    return slot.days.map { d -> val st = (d - 1) * 1440 + slot.startMin; st to st + len }
}

fun overlapMessage(slots: List<Slot>, i: Int): String? {
    val a = ranges(slots[i])
    if (a.isEmpty()) return null
    for (j in slots.indices) {
        if (j == i) continue
        val b = ranges(slots[j])
        val hit = a.any { x -> b.any { y -> x.first < y.second && y.first < x.second } } ||
            a.any { x -> b.any { y -> x.first + 10080 < y.second && y.first < x.second + 10080 } }
        if (hit && j < i) {
            val days = slots[i].days.intersect(slots[j].days).sorted()
            val dayText = when {
                days == listOf(1, 2, 3, 4, 5) -> "週一至五"
                days.size == 7 -> "每日"
                else -> days.joinToString("、") { "週" + ZhWeek[it - 1] }
            }
            val other = slots[j]
            val label = if (other.allDay) "全時段" else slotTimeText(other)
            return "和 $label 重疊（$dayText），改好才能儲存"
        }
    }
    return null
}

@Composable
fun EditSceneScreen(store: Store, nav: Nav, id: String?) {
    val existing = id?.let { e -> store.scenes.firstOrNull { it.id == e } }
    val isNew = existing == null
    val draft = remember {
        existing?.let { copyScene(it) } ?: Scene(store.newId(), "", "home", true, mutableListOf(), null, slots = mutableListOf(Slot(true, -1, -1, mutableSetOf(1, 2, 3, 4, 5, 6, 7), null)))
    }
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++ }
    tick
    var sheet by remember { mutableStateOf<String?>(null) } // wifi | device | nobt | playing | leave
    var slotSheet by remember { mutableStateOf<Pair<Int, String>?>(null) } // index to start|end|playlist
    var confirmDelete by remember { mutableStateOf(false) }
    var showTriggerHelp by remember { mutableStateOf(false) }
    // Volume preview: restore the earlier media volume when this screen goes away.
    val previewCtx = LocalContext.current
    DisposableEffect(Unit) {
        onDispose { io.molly.music.scene.VolumePreview.restore(previewCtx) }
    }

    val overlaps = draft.slots.indices.map { overlapMessage(draft.slots, it) }
    val hasOverlap = overlaps.any { it != null }
    val incomplete = draft.slots.any { !it.allDay && (it.startMin < 0 || it.endMin < 0) }
    val noDays = draft.slots.any { it.days.isEmpty() }
    val hasDevice = draft.deviceNames().isNotEmpty()
    val hasPlaylist = draft.slots.any { !it.playlistId.isNullOrBlank() }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().imePadding()) {
        PageHeader(if (isNew) "新增場景" else "編輯場景", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            if (!isNew) {
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, P.chipBorder, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("啟用場景", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    MollySwitch(draft.enabled) { draft.enabled = it; refresh() }
                }
                Spacer(Modifier.height(12.dp))
            }
            LabeledField("場景名稱", draft.name, { draft.name = it; refresh() }, "輸入場景名稱")
            Spacer(Modifier.height(14.dp))
            SectionLabel("圖標", Modifier.padding(start = 2.dp))
            Spacer(Modifier.height(8.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                SceneIcons.forEach { ic ->
                    val sel = draft.icon == ic
                    Box(
                        Modifier.size(48.dp).clip(CircleShape).background(if (sel) P.ink else Color.Transparent)
                            .border(1.dp, if (sel) P.ink else P.chipBorder, CircleShape).clickNoRipple { draft.icon = ic; refresh() },
                        contentAlignment = Alignment.Center
                    ) { MmIcon(sceneIconRes(ic), ic, if (sel) P.onInk else P.ink, 24.dp) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                SectionLabel("什麼時候", Modifier.padding(start = 2.dp))
                Spacer(Modifier.width(6.dp))
                Icon(
                    Icons.Outlined.HelpOutline, "什麼時候會觸發說明", tint = P.sub,
                    modifier = Modifier.size(22.dp).clickNoRipple { showTriggerHelp = true },
                )
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, P.chipBorder, RoundedCornerShape(18.dp))) {
                TriggerRow("Wi-Fi", "可以不選", when (draft.wifi.size) { 0 -> "選擇"; 1 -> draft.wifi[0]; else -> "已選 ${draft.wifi.size} 個" }) { sheet = "wifi" }
                HairLine(Modifier.padding(horizontal = 16.dp))
                TriggerRow("裝置", "可以不選", when (draft.deviceNames().size) { 0 -> "選擇"; 1 -> draft.deviceNames()[0]; else -> "已選 ${draft.deviceNames().size} 個" }) { sheet = "device" }
            }
            Spacer(Modifier.height(8.dp))
            Text("到了就做一次：裝置沒連上就先連，然後打開歌單。只填裝置的話，一連上就打開歌單。", color = P.sub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 2.dp))
            Spacer(Modifier.height(16.dp))
            SectionLabel("打開哪張歌單", Modifier.padding(start = 2.dp))
            Spacer(Modifier.height(8.dp))
            draft.slots.forEachIndexed { i, sl ->
                SlotCard(store, sl, overlaps[i], canRemove = draft.slots.size > 1,
                    onChange = { refresh() },
                    onRemove = { draft.slots.removeAt(i); refresh() },
                    onPickStart = { slotSheet = i to "start" },
                    onPickEnd = { slotSheet = i to "end" },
                    onPickPlaylist = { slotSheet = i to "playlist" })
                Spacer(Modifier.height(10.dp))
            }
            Box(Modifier.height(44.dp).clip(RoundedCornerShape(50)).border(1.dp, P.chipBorder, RoundedCornerShape(50)).clickNoRipple {
                draft.slots.add(Slot(false, -1, -1, mutableSetOf(), null)); refresh()
            }.padding(horizontal = 18.dp), contentAlignment = Alignment.Center) {
                Text("＋ 加一個時段", color = P.ink, fontSize = 15.sp)
            }
            Spacer(Modifier.height(8.dp))
            Text("星期幾按開始那天算：週五 18:00 到翌日 01:30 算週五。", color = P.sub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 2.dp))
            if (draft.slots.size > 1 && draft.slots.any { it.allDay }) {
                Spacer(Modifier.height(6.dp))
                Text("全時段會蓋過相同星期的其他時段；可以關掉全時段，或刪除其中一個時段。", color = P.sub, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 2.dp))
            }
            if (hasDevice || hasPlaylist) {
                Spacer(Modifier.height(16.dp))
                SectionLabel("聲音怎麼放", Modifier.padding(start = 2.dp))
                Spacer(Modifier.height(8.dp))
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, P.chipBorder, RoundedCornerShape(18.dp))) {
                    if (hasDevice) TriggerRow("沒連耳機／藍牙時", null, noBtLabel(draft.noBt)) { sheet = "nobt" }
                    if (hasDevice && hasPlaylist) HairLine(Modifier.padding(horizontal = 16.dp))
                    if (hasPlaylist) TriggerRow("正在播歌時", null, playingLabel(draft.whilePlaying)) { sheet = "playing" }
                    if (hasDevice) Text("手機靜音時不播。通知點一下才開始播。", color = P.sub, fontSize = 12.sp, modifier = Modifier.padding(start = 16.dp, bottom = 12.dp))
                }
                Spacer(Modifier.height(12.dp))
                // 18:01 「自動設媒體音量」
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(1.5.dp, Color(0xFFA39DA0), RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("自動設媒體音量", color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                        MollySwitch(draft.autoVolume) { draft.autoVolume = it; refresh() }
                    }
                    if (draft.autoVolume) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Slider(
                                value = draft.volumePct.toFloat(),
                                onValueChange = {
                                    draft.volumePct = Math.round(it).coerceIn(0, 100); refresh()
                                    io.molly.music.scene.VolumePreview.preview(previewCtx, draft.volumePct)
                                },
                                valueRange = 0f..100f,
                                modifier = Modifier.weight(1f),
                                colors = SliderDefaults.colors(thumbColor = P.ink, activeTrackColor = P.ink, inactiveTrackColor = P.line),
                            )
                            Text("${draft.volumePct}%", color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Text("每個場景各記各的。靜音生效時不調。", color = P.sub, fontSize = 12.sp, modifier = Modifier.padding(bottom = 6.dp))
                }
                Spacer(Modifier.height(20.dp))
            }
            if (hasOverlap || incomplete || noDays) {
                Text(
                    when {
                        hasOverlap -> "時段重疊，改好才能儲存"
                        incomplete -> "有時段未選時間"
                        else -> "有時段未選星期"
                    },
                    color = P.danger, fontSize = 13.sp, modifier = Modifier.padding(bottom = 8.dp),
                )
            }
            if (isNew) {
                BlackButton("儲存", {
                    store.scenes.add(draft); store.touch(); nav.pop()
                }, enabled = !hasOverlap && !incomplete && !noDays && draft.name.isNotBlank())
            } else {
                BlackButton("儲存", {
                    val idx = store.scenes.indexOfFirst { it.id == existing!!.id }
                    if (idx >= 0) store.scenes[idx] = draft
                    store.touch(); nav.pop()
                }, enabled = !hasOverlap && !incomplete && !noDays)
                Spacer(Modifier.height(12.dp))
                OutlineButton("刪除場景", { confirmDelete = true }, color = P.danger)
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    when (sheet) {
        "wifi" -> WifiSheet(store, draft.wifi.toList(), false, { draft.wifi.clear(); draft.wifi.addAll(it); refresh(); sheet = null }, { sheet = null })
        "device" -> DeviceSheet(draft.deviceNames(), { picked ->
            draft.devices = picked.toMutableList()
            draft.device = picked.firstOrNull()
            refresh(); sheet = null
        }, { sheet = null })
        "nobt" -> OptionSheet("沒連耳機／藍牙時", listOf(
            Triple("notify", "只通知我", "點通知才開始播"),
            Triple("speaker", "用手機喇叭播", "手機靜音時仍然不播"),
            Triple("none", "不做事", "不播，也不通知")), draft.noBt, { draft.noBt = it; refresh(); sheet = null }, { sheet = null })
        "playing" -> OptionSheet("正在播歌時", listOf(
            Triple("after", "播完這首再換", "不打斷現在這首"),
            Triple("now", "馬上換", "立刻切到新歌單"),
            Triple("keep", "不打斷", "繼續播原本的")), draft.whilePlaying, { draft.whilePlaying = it; refresh(); sheet = null }, { sheet = null })
        "leave" -> ChoiceDialog("離開多久算走了", listOf(1, 3, 5, 10, 15, 30).map { "$it 分鐘" }, listOf(1, 3, 5, 10, 15, 30).indexOf(draft.leaveMin), { sheet = null }) {
            draft.leaveMin = listOf(1, 3, 5, 10, 15, 30)[it]; refresh(); sheet = null
        }
    }
    slotSheet?.let { (i, kind) ->
        val sl = draft.slots.getOrNull(i)
        if (sl == null) slotSheet = null
        else when (kind) {
            "playlist" -> PlaylistSheet(store, sl.playlistId, { sl.playlistId = it; refresh(); slotSheet = null }, { slotSheet = null })
            "start" -> TimeSheet("開始時間", null, sl.startMin, { sl.startMin = it; if (sl.endMin < 0) sl.endMin = (it + 120) % 1440; refresh(); slotSheet = null }, { slotSheet = null })
            "end" -> TimeSheet("結束時間", sl.startMin, sl.endMin, { sl.endMin = it; refresh(); slotSheet = null }, { slotSheet = null })
        }
    }
    if (showTriggerHelp) {
        AlertDialog(
            onDismissRequest = { showTriggerHelp = false }, containerColor = P.card,
            title = { Text("什麼時候會觸發", color = P.ink, fontWeight = FontWeight.Bold) },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    listOf(
                        "條件" to "Wi‑Fi 和裝置都可以不選，但至少填一個。同一欄多選時，任何一個連上就算。",
                        "時段" to "在時段內一連上就做一次。跨過午夜的時段按開始那天算星期幾。",
                        "裝置" to "選了裝置但沒連上，會先試著連，再打開歌單。如果範圍內有多個裝置未連接，通常會以最後連接的裝置播放，歌單只會開一次。",
                        "同時符合" to "後觸發的場景蓋過前面的。",
                        "靜音" to "靜音生效時不播、不調音量。",
                    ).forEach { (heading, body) ->
                        Text(heading, color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(4.dp))
                        Text(body, color = P.sub, fontSize = 14.sp, lineHeight = 22.sp)
                        Spacer(Modifier.height(14.dp))
                    }
                }
            },
            confirmButton = { TextButton(onClick = { showTriggerHelp = false }) { Text("知道", color = P.ink) } },
        )
    }
    if (confirmDelete) {
        AlertDialog(onDismissRequest = { confirmDelete = false }, containerColor = P.card,
            title = { Text("刪除場景", color = P.ink) },
            text = { Text("刪除「${draft.name}」？", color = P.ink) },
            confirmButton = { TextButton(onClick = { store.scenes.removeAll { it.id == id }; store.touch(); confirmDelete = false; nav.popToRoot() }) { Text("刪除", color = P.danger) } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消", color = P.ink) } })
    }
}

fun noBtLabel(v: String) = when (v) { "speaker" -> "用手機喇叭播"; "none" -> "不做事"; else -> "只通知我" }
fun playingLabel(v: String) = when (v) { "now" -> "馬上換"; "keep" -> "不打斷"; else -> "播完這首再換" }

@Composable
fun TriggerRow(title: String, sub: String?, value: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickNoRipple(onClick).padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
            if (sub != null) Text(sub, color = P.sub, fontSize = 12.sp)
        }
        Text(value, color = P.ink, fontSize = 15.sp)
        Chevron()
    }
}

@Composable
fun SlotCard(
    store: Store, sl: Slot, overlap: String?, canRemove: Boolean,
    onChange: () -> Unit, onRemove: () -> Unit, onPickStart: () -> Unit, onPickEnd: () -> Unit, onPickPlaylist: () -> Unit,
) {
    val warn = overlap != null
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
            .border(if (warn) 1.5.dp else 1.dp, if (warn) P.ink else P.chipBorder, RoundedCornerShape(18.dp)).padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("全時段", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            if (sl.allDay && canRemove) {
                Icon(Icons.Outlined.Close, "刪除時段", tint = P.sub, modifier = Modifier.size(24.dp).clickNoRipple { onRemove() })
                Spacer(Modifier.width(12.dp))
            }
            MollySwitch(sl.allDay) { sl.allDay = it; onChange() }
        }
        if (!sl.allDay) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("開始 – 結束", color = P.sub, fontSize = 12.sp)
                    Spacer(Modifier.height(2.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        val startLabel = if (sl.startMin < 0) "開始" else fmtMin(sl.startMin)
                        val endLabel = when {
                            sl.endMin < 0 -> "結束"
                            sl.startMin >= 0 && sl.endMin <= sl.startMin -> "翌日 " + fmtMin(sl.endMin)
                            else -> fmtMin(sl.endMin)
                        }
                        Text(
                            startLabel,
                            color = if (sl.startMin < 0) P.faint else P.ink,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickNoRipple { onPickStart() },
                        )
                        Text(" – ", color = P.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                        Text(
                            endLabel,
                            color = if (sl.endMin < 0) P.faint else P.ink,
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.clickNoRipple { onPickEnd() },
                        )
                    }                }
                if (canRemove) Icon(Icons.Outlined.Close, "刪除時段", tint = P.sub, modifier = Modifier.size(24.dp).clickNoRipple { onRemove() })
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            for (d in 1..7) {
                val sel = sl.days.contains(d)
                Box(
                    Modifier.size(38.dp).clip(CircleShape).background(if (sel) P.ink else Color.Transparent)
                        .border(1.dp, if (sel) P.ink else P.chipBorder, CircleShape).clickNoRipple {
                        val next = sl.days.toMutableSet()
                        if (sel) next.remove(d) else next.add(d)
                        sl.days = next
                        onChange()
                    },
                    contentAlignment = Alignment.Center
                ) { Text(ZhWeek[d - 1], color = if (sel) P.onInk else P.ink, fontSize = 14.sp) }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().clickNoRipple { onPickPlaylist() }, verticalAlignment = Alignment.CenterVertically) {
            Text("歌單", color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
            val pl = store.playlist(sl.playlistId)
            if (pl != null) {
                Vinyl(26.dp, CoverColors[pl.color % CoverColors.size], pl.icon, rememberCover(pl.coverPath))
                Spacer(Modifier.width(8.dp))
            }
            Text(pl?.name ?: "選歌單", color = P.ink, fontSize = 15.sp)
            Chevron()
        }
        if (overlap != null) {
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.WarningAmber, null, tint = P.ink, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(6.dp))
                Text(overlap, color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------------- bottom sheets ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SheetFrame(onDismiss: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxH = LocalConfiguration.current.screenHeightDp.dp * 0.8f
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card) {
        Column(Modifier.fillMaxWidth().heightIn(max = maxH).padding(horizontal = 22.dp).padding(bottom = 20.dp), content = content)
    }
}

@Composable
fun WifiSheet(store: Store, initial: List<String>, single: Boolean, onDone: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var selected by remember { mutableStateOf(initial.toSet()) }
    var nets by remember { mutableStateOf(DeviceInfo.wifiList(ctx)) }
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions()) {
        nets = DeviceInfo.wifiList(ctx)
    }
    LaunchedEffect(Unit) {
        permLauncher.launch(arrayOf(android.Manifest.permission.ACCESS_FINE_LOCATION, android.Manifest.permission.NEARBY_WIFI_DEVICES))
    }
    SheetFrame(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("選擇 Wi‑Fi", color = P.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text("可多選，連上任何一個都算", color = P.sub, fontSize = 13.sp)
            }
            SmallPill("清空", { selected = emptySet() })
        }
        Spacer(Modifier.height(8.dp))
        if (nets.isEmpty()) {
            Text("未見到 Wi‑Fi。要允許位置或附近裝置權限，並開啟 Wi‑Fi，先會列出附近網絡。", color = P.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
        }
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            nets.forEach { n ->
                val checked = selected.contains(n.ssid)
                Row(Modifier.fillMaxWidth().clickNoRipple {
                    selected = if (single) setOf(n.ssid) else if (checked) selected - n.ssid else selected + n.ssid
                }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(n.ssid, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (n.connected) "已連線" else "附近", color = P.sub, fontSize = 13.sp)
                    }
                    CheckBox(checked)
                }
                HairLine()
            }
        }
        Spacer(Modifier.height(14.dp))
        BlackButton(if (selected.isEmpty()) "確定（未選）" else "確定（已選 ${selected.size} 個）", { onDone(selected.toList()) })
    }
}

@Composable
fun DeviceSheet(current: List<String>, onDone: (List<String>) -> Unit, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val selected = remember { mutableStateListOf<String>().also { it.addAll(current) } }
    var devices by remember { mutableStateOf(DeviceInfo.btList(ctx)
            .groupBy { it.name }
            .map { (_, duplicates) -> duplicates.firstOrNull { it.connected } ?: duplicates.first() }
            .sortedByDescending { it.connected }) }
    val permLauncher = androidx.activity.compose.rememberLauncherForActivityResult(androidx.activity.result.contract.ActivityResultContracts.RequestPermission()) {
        devices = DeviceInfo.btList(ctx)
            .groupBy { it.name }
            .map { (_, duplicates) -> duplicates.firstOrNull { it.connected } ?: duplicates.first() }
            .sortedByDescending { it.connected }
    }
    LaunchedEffect(Unit) { if (android.os.Build.VERSION.SDK_INT >= 31) permLauncher.launch(android.Manifest.permission.BLUETOOTH_CONNECT) }
    SheetFrame(onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("選擇裝置", color = P.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
            SmallPill("清空", { selected.clear() })
        }
        Spacer(Modifier.height(8.dp))
        if (devices.isEmpty()) Text("未見到配對過的藍牙裝置。請先在系統設定配對，並允許藍牙權限。", color = P.sub, fontSize = 13.sp, modifier = Modifier.padding(vertical = 12.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            devices.forEach { d ->
                Row(Modifier.fillMaxWidth().clickNoRipple {
                    if (d.name in selected) selected.remove(d.name) else selected.add(d.name)
                }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(d.name, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(if (d.connected) "已連線" else "配對過", color = P.sub, fontSize = 13.sp)
                    }
                    CheckBox(d.name in selected)
                }
                HairLine()
            }
        }
        HairLine()
        Row(Modifier.fillMaxWidth().clickNoRipple {
                val w = io.molly.music.data.WIRED_HEADPHONES
                if (w in selected) selected.remove(w) else selected.add(w)
            }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(io.molly.music.data.WIRED_HEADPHONES, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text("固定選項", color = P.sub, fontSize = 13.sp)
                }
                CheckBox(io.molly.music.data.WIRED_HEADPHONES in selected)
            }
        Spacer(Modifier.height(8.dp))
        Text("可多選，連上任何一個都算", color = P.sub, fontSize = 13.sp)
        Spacer(Modifier.height(14.dp))
        BlackButton(if (selected.isEmpty()) "確定" else "確定（已選 ${selected.size} 個）", { onDone(selected.toList()) })
    }
}

@Composable
fun PlaylistSheet(store: Store, current: String?, onDone: (String?) -> Unit, onDismiss: () -> Unit) {
    SheetFrame(onDismiss) {
        Text("選擇歌單", color = P.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState())) {
            store.playlists.forEach { p ->
                Row(Modifier.fillMaxWidth().clickNoRipple { onDone(p.id) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Vinyl(44.dp, CoverColors[p.color % CoverColors.size], p.icon, rememberCover(p.coverPath))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(p.name, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Text(p.genres.joinToString(" · "), color = P.sub, fontSize = 13.sp)
                    }
                    RadioDot(current == p.id)
                }
                HairLine()
            }
        }
    }
}

@Composable
fun OptionSheet(title: String, options: List<Triple<String, String, String>>, current: String, onDone: (String) -> Unit, onDismiss: () -> Unit) {
    SheetFrame(onDismiss) {
        Text(title, color = P.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        options.forEach { (key, label, sub) ->
            Row(Modifier.fillMaxWidth().clickNoRipple { onDone(key) }.padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(label, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Text(sub, color = P.sub, fontSize = 13.sp)
                }
                RadioDot(current == key)
            }
            HairLine()
        }
    }
}

@Composable
fun TimeSheet(title: String, startMin: Int?, initial: Int, onDone: (Int) -> Unit, onDismiss: () -> Unit) {
    val init = if (initial < 0) 0 else initial
    var hour by remember { mutableIntStateOf(init / 60) }
    var minute by remember { mutableIntStateOf((init % 60) / 5 * 5) }
    SheetFrame(onDismiss) {
        Text(title, color = P.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (startMin != null && startMin >= 0) Text("早過開始時間（${fmtMin(startMin)}）就算翌日", color = P.sub, fontSize = 13.sp)
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
            Wheel((0..23).toList(), hour, { hour = it })
            Spacer(Modifier.width(28.dp))
            Wheel((0..55 step 5).toList(), minute, { minute = it })
        }
        Spacer(Modifier.height(16.dp))
        val picked = hour * 60 + minute
        val next = startMin != null && startMin >= 0 && picked <= startMin
        BlackButton("確定 · ${if (next) "翌日 " else ""}${fmtMin(picked)}", { onDone(picked) })
    }
}

@Composable
fun Wheel(values: List<Int>, selected: Int, onSelect: (Int) -> Unit) {
    // System NumberPicker: the old LazyColumn snap wheel froze inside the bottom sheet.
    AndroidView(
        modifier = Modifier.width(90.dp).height(156.dp),
        factory = { ctx ->
            android.widget.NumberPicker(ctx).apply {
                wrapSelectorWheel = true
                minValue = 0
                maxValue = (values.size - 1).coerceAtLeast(0)
                displayedValues = values.map { "%02d".format(it) }.toTypedArray()
                value = values.indexOf(selected).coerceAtLeast(0)
                setOnValueChangedListener { _, _, newIndex ->
                    values.getOrNull(newIndex)?.let { onSelect(it) }
                }
            }
        },
        update = { picker ->
            val idx = values.indexOf(selected).coerceAtLeast(0)
            if (picker.value != idx) picker.value = idx
        },
    )
}
