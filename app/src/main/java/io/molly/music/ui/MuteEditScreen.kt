package io.molly.music.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.Nav
import io.molly.music.data.MutePlace
import io.molly.music.data.Store

fun muteModeLabel(mode: String) = when (mode) {
    "dnd" -> "DND"
    "media" -> "只禁媒體"
    "ringer" -> "只禁鈴聲"
    else -> "不靜音"
}

@Composable
fun ModePills(mode: String, onChange: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(listOf("dnd" to "DND", "media" to "只禁媒體"), listOf("ringer" to "只禁鈴聲", "none" to "不靜音")).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (k, label) ->
                    val sel = mode == k
                    Box(
                        Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp))
                            .background(if (sel) P.ink else Color.Transparent)
                            .border(1.5.dp, P.ink, RoundedCornerShape(24.dp))
                            .clickNoRipple { onChange(k) },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, color = if (sel) P.onInk else P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

private val restoreChoices = listOf(1, 3, 5, 8, 10, 15, 30)

@Composable
private fun RestoreRow(minutes: Int, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).clickNoRipple(onClick),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("手動調節後還原", color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
        Text("$minutes 分鐘", color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        Chevron()
    }
}

@Composable
private fun MuteCardBox(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp)).border(1.5.dp, Color(0xFFA39DA0), RoundedCornerShape(20.dp))
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
        content = content,
    )
}

/** 18:01 page 35 全天靜音 */
@Composable
fun MuteAllScreen(store: Store, nav: Nav) {
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++; store.touch() }
    tick
    var pickMin by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("全天靜音", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (store.muteEnabled) DndAccessWarning()
            Text("全天候 · 不限地點", color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            MuteCardBox {
                ModePills(store.muteAlwaysMode) { store.muteAlwaysMode = it; refresh() }
                ToggleRow("保持鈴聲打開", null, store.muteKeepRinger) { store.muteKeepRinger = it; refresh() }
                RestoreRow(store.muteRestoreMin) { pickMin = true }
            }
            Text("連接藍牙、有線或 USB 耳機時，會將「完全靜音」的請勿打擾改為「只允許優先通知」，並恢復音量。",
                color = P.sub, fontSize = 12.sp, lineHeight = 18.sp)
            Spacer(Modifier.height(28.dp))
        }
    }
    if (pickMin) ChoiceDialog("手動調節後還原", restoreChoices.map { "$it 分鐘" }, restoreChoices.indexOf(store.muteRestoreMin).coerceAtLeast(0), { pickMin = false }) {
        store.muteRestoreMin = restoreChoices[it]; refresh(); pickMin = false
    }
}

/** 18:01 page 26 地點靜音 */
@Composable
fun MutePlaceScreen(store: Store, nav: Nav, placeId: String) {
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++; store.touch() }
    tick
    val place = store.mutePlaces.firstOrNull { it.id == placeId }
    if (place == null) {
        LaunchedEffect(Unit) { nav.pop() }
        return
    }
    var pickMin by remember { mutableStateOf(false) }
    var editWifi by remember { mutableStateOf(false) }
    var rename by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf("") }
    var confirmRemove by remember { mutableStateOf(false) }
    val inkColor = P.ink

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("地點靜音", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (place.enabled) DndAccessWarning()
            Text("指定地點 · 蓋過全天", color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
            MuteCardBox {
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Row(
                            Modifier.drawBehind {
                                val y = size.height - 1.dp.toPx()
                                drawLine(inkColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5.dp.toPx(),
                                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx())))
                            }.clickNoRipple { renameText = place.name; rename = true }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(place.name, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.width(8.dp))
                            MmIcon(io.molly.music.R.drawable.ic_mm_edit, "改地點名稱", P.ink, 16.dp)
                        }
                        Spacer(Modifier.height(4.dp))
                        Text("Wi‑Fi：" + place.networks().joinToString("、"), color = P.sub, fontSize = 12.sp,
                            modifier = Modifier.clickNoRipple { editWifi = true })
                    }
                    Box(Modifier.size(40.dp).clickNoRipple { confirmRemove = true }, contentAlignment = Alignment.Center) {
                        Text("✕", color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    }
                }
                ModePills(place.mode) { place.mode = it; refresh() }
                RestoreRow(place.restoreMin) { pickMin = true }
            }
            Spacer(Modifier.height(28.dp))
        }
    }
    if (pickMin) ChoiceDialog("手動調節後還原", restoreChoices.map { "$it 分鐘" }, restoreChoices.indexOf(place.restoreMin).coerceAtLeast(0), { pickMin = false }) {
        place.restoreMin = restoreChoices[it]; refresh(); pickMin = false
    }
    if (editWifi) {
        WifiSheet(store, place.networks(), single = false, onDone = { picked ->
            val nets = picked.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            if (nets.isNotEmpty()) {
                place.wifi = nets.first()
                place.wifis = nets.toMutableList()
                refresh()
            }
            editWifi = false
        }, onDismiss = { editWifi = false })
    }
    if (rename) {
        AlertDialog(
            onDismissRequest = { rename = false }, containerColor = P.card,
            title = { Text("地點名稱", color = P.ink) },
            text = { LabeledField("名稱", renameText, { renameText = it }, "例如公司") },
            confirmButton = {
                TextButton(onClick = {
                    place.name = renameText.trim().ifBlank { place.name }; refresh(); rename = false
                }) { Text("儲存", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { rename = false }) { Text("取消", color = P.ink) } }
        )
    }
    if (confirmRemove) {
        AlertDialog(
            onDismissRequest = { confirmRemove = false }, containerColor = P.card,
            title = { Text("移除地點", color = P.ink) },
            text = { Text("移除「${place.name}」？", color = P.ink) },
            confirmButton = {
                TextButton(onClick = {
                    store.mutePlaces.removeAll { it.id == place.id }; refresh(); confirmRemove = false; nav.pop()
                }) { Text("移除", color = P.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmRemove = false }) { Text("取消", color = P.ink) } }
        )
    }
}
@Composable
fun DndAccessWarning(modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val nm = remember { ctx.getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager }
    var granted by remember { mutableStateOf(nm.isNotificationPolicyAccessGranted) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) granted = nm.isNotificationPolicyAccessGranted
        }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    if (!granted) {
        Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.2.dp, P.ink, RoundedCornerShape(18.dp)).padding(16.dp)) {
            Text("需要請勿打擾權限", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text("未開啟這個權限，MollyMusic 無法開啟請勿打擾，也無法在連接耳機時將它改為只允許優先通知。", color = P.sub, fontSize = 13.sp)
            Spacer(Modifier.height(10.dp))
            Text("前往開啟", color = P.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold,
                modifier = Modifier.fillMaxWidth().clickNoRipple {
                    try {
                        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_POLICY_ACCESS_SETTINGS))
                    } catch (_: Exception) {
                        android.widget.Toast.makeText(ctx, "無法開啟設定，請手動到系統設定開啟 MollyMusic 的請勿打擾權限。", android.widget.Toast.LENGTH_LONG).show()
                    }
                }.padding(vertical = 8.dp))
        }
    }
}

/** Latest mockup page 34: global mute and places on one page. */
@Composable
fun MuteCombinedScreen(store: Store, nav: Nav) {
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++; store.touch() }
    tick
    var pickGlobal by remember { mutableStateOf(false) }
    var pickPlace by remember { mutableStateOf<String?>(null) }
    var renamePlace by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var add by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("靜音", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.dp, P.chipBorder, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("啟用靜音", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                MollySwitch(store.muteEnabled) {
                    store.muteEnabled = it
                    refresh()
                    io.molly.music.scene.SceneMonitorService.startIfNeeded(io.molly.music.MollyApp.instance)
                }
            }
            Text("全局", color = P.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            MuteCardBox {
                ModePills(store.muteAlwaysMode) { store.muteAlwaysMode = it; refresh() }
                if (store.muteAlwaysMode == "media" || store.muteAlwaysMode == "none") {
                    ToggleRow("保持鈴聲打開", "期間被靜音的話，時間到自動恢復", store.muteKeepRinger) { store.muteKeepRinger = it; refresh() }
                }
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickNoRipple { pickGlobal = true }, verticalAlignment = Alignment.CenterVertically) {
                    Text("幾分鐘後恢復", color = P.ink, fontSize = 15.sp, modifier = Modifier.weight(1f))
                    Text("${store.muteRestoreMin} 分鐘", color = P.ink, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Chevron()
                }
            }
            Text("指定地點 · 蓋過全局", color = P.ink, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            store.mutePlaces.forEach { place ->
                MuteCardBox {
                    Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Row(
                                Modifier.clickNoRipple { renamePlace = place.id; renameText = place.name }.padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(place.name, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                                Spacer(Modifier.width(8.dp))
                                MmIcon(io.molly.music.R.drawable.ic_mm_edit, "改地點名稱", P.ink, 16.dp)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text("Wi‑Fi：" + place.networks().joinToString("、"), color = P.sub, fontSize = 12.sp)
                        }
                        Box(Modifier.size(40.dp).clickNoRipple {
                            store.mutePlaces.removeAll { it.id == place.id }; refresh()
                        }, contentAlignment = Alignment.Center) {
                            Text("✕", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    ModePills(place.mode) { place.mode = it; refresh() }
                    RestoreRow(place.restoreMin) { pickPlace = place.id }
                }
            }
            Box(
                Modifier.height(44.dp).clip(RoundedCornerShape(50)).border(1.dp, P.chipBorder, RoundedCornerShape(50)).clickNoRipple { add = true }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("＋ 加一個地點", color = P.ink, fontSize = 15.sp) }
            Spacer(Modifier.height(28.dp))
        }
    }
    if (pickGlobal) ChoiceDialog("幾分鐘後恢復", restoreChoices.map { "$it 分鐘" }, restoreChoices.indexOf(store.muteRestoreMin).coerceAtLeast(0), { pickGlobal = false }) {
        store.muteRestoreMin = restoreChoices[it]; refresh(); pickGlobal = false
    }
    pickPlace?.let { pid ->
        val place = store.mutePlaces.firstOrNull { it.id == pid }
        if (place != null) ChoiceDialog("手動調節後還原", restoreChoices.map { "$it 分鐘" }, restoreChoices.indexOf(place.restoreMin).coerceAtLeast(0), { pickPlace = null }) {
            place.restoreMin = restoreChoices[it]; refresh(); pickPlace = null
        }
    }
    renamePlace?.let { pid ->
        val place = store.mutePlaces.firstOrNull { it.id == pid }
        if (place != null) AlertDialog(
            onDismissRequest = { renamePlace = null }, containerColor = P.card,
            title = { Text("地點名稱", color = P.ink) },
            text = { LabeledField("名稱", renameText, { renameText = it }, "例如公司") },
            confirmButton = {
                TextButton(onClick = {
                    place.name = renameText.trim().ifBlank { place.name }
                    refresh()
                    renamePlace = null
                }) { Text("儲存", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { renamePlace = null }) { Text("取消", color = P.ink) } },
        )
    }
    if (add) {
        WifiSheet(store, emptyList(), single = false, onDone = { picked ->
            val nets = picked.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
            val ssid = nets.firstOrNull()
            if (ssid != null) {
                val name = if (ssid == "Office-HK") "公司" else ssid
                store.mutePlaces.add(MutePlace(store.newId(), name, ssid, "dnd", 1, true, nets.toMutableList()))
                refresh()
            }
            add = false
        }, onDismiss = { add = false })
    }
}
