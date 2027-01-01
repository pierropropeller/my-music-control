package io.molly.music.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.Nav
import io.molly.music.data.Play
import io.molly.music.data.Store

@OptIn(ExperimentalFoundationApi::class)
fun Modifier.combinedClickableSafe(onClick: () -> Unit, onLongClick: () -> Unit): Modifier =
    this.combinedClickable(onClick = onClick, onLongClick = onLongClick)

@Composable
fun ConfirmDeleteDialog(title: String, body: String, confirm: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = P.card,
        title = { Text(title, color = P.ink, fontWeight = FontWeight.Bold) },
        text = { Text(body, color = P.sub) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirm, color = P.danger, fontWeight = FontWeight.Bold) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消", color = P.ink) } },
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GenrePickSheet(store: Store, p: Play, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var picked by remember { mutableStateOf(p.genre) }
    var whole by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val options = (store.genres + store.genreGroups.map { it.name } + store.plays.map { it.genre }.filter { it.isNotBlank() && it != "Unknown" }).distinct()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Text(p.title, color = P.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("${p.artist} · 曲風：${p.genre.ifBlank { "unknown" }}，手動加一個", color = P.sub, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            Flowish(options, picked) { picked = it }
            Spacer(Modifier.height(8.dp))
            Box(
                Modifier.height(44.dp).clip(RoundedCornerShape(50)).border(1.dp, P.chipBorder, RoundedCornerShape(50))
                    .clickNoRipple { adding = true }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("＋ 新標籤", color = P.ink, fontSize = 15.sp) }
            Spacer(Modifier.height(12.dp))
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clickNoRipple { whole = !whole }) {
                CheckBox(whole)
                Spacer(Modifier.width(8.dp))
                Text("同一首歌以後都用這個標籤。", color = P.sub, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            BlackButton("儲存", {
                if (picked.isNotBlank()) store.setManualGenre(p.id, picked, whole)
                onDismiss()
            })
        }
    }
    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false },
            containerColor = P.card,
            title = { Text("新標籤", color = P.ink) },
            text = { LabeledField("名稱", custom, { custom = it }, "例如 爵士") },
            confirmButton = {
                TextButton(onClick = {
                    val t = custom.trim()
                    if (t.isNotEmpty()) {
                        if (t !in store.genres) { store.genres.add(t); store.touch() }
                        picked = t
                    }
                    adding = false
                }) { Text("加入", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("取消", color = P.ink) } },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun Flowish(options: List<String>, picked: String, onPick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { g ->
            Pill(g, picked == g, { onPick(g) }, hPad = 16.dp)
        }
    }
}

@Composable
fun GenreGroupsScreen(store: Store, nav: Nav) {
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++; store.touch() }
    tick
    var rename by remember { mutableStateOf<Int?>(null) }
    var renameText by remember { mutableStateOf("") }
    val grouped = store.genreGroups.flatMap { it.members }.toSet()
    val ungrouped = (store.plays.map { it.genre } + store.genres)
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "Unknown" && it !in grouped && store.genreGroups.none { g -> g.name == it } }
        .distinct()
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("歸類標籤", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("把識別到的細標籤併成一類，記錄頁只顯示大類。", color = P.sub, fontSize = 14.sp)
            Spacer(Modifier.height(12.dp))
            store.genreGroups.forEachIndexed { gi, g ->
                val empty = g.members.isEmpty()
                Column(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp))
                        .then(if (empty) Modifier.dashedBorder(1.dp, P.chipBorder, 18.dp) else Modifier.border(1.dp, P.chipBorder, RoundedCornerShape(18.dp)))
                        .padding(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(g.name, color = P.ink, fontSize = 18.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                        if (empty) {
                            Text("✕", color = P.sub, fontSize = 18.sp, modifier = Modifier.clickNoRipple {
                                store.genreGroups.removeAt(gi); refresh()
                            }.padding(6.dp))
                        } else {
                            MmIcon(io.molly.music.R.drawable.ic_mm_edit, "改名", P.ink, 18.dp, Modifier.clickNoRipple { rename = gi; renameText = g.name })
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    if (empty) {
                        Text("空的組：拖標籤進來。記錄頁不顯示，按 ✕ 可刪掉。", color = P.sub, fontSize = 13.sp)
                    }
                    ChipWrap(g.members, removable = true) { m ->
                        g.members = g.members - m
                        refresh()
                    }
                    if (ungrouped.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Text("加入：", color = P.sub, fontSize = 12.sp)
                        ChipWrap(ungrouped, removable = false) { m ->
                            g.members = (g.members + m).distinct()
                            refresh()
                        }
                    }
                }
                Spacer(Modifier.height(10.dp))
            }
            Text("還沒歸類", color = P.sub, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(8.dp))
            if (ungrouped.isEmpty()) Text("沒有未歸類的標籤", color = P.faint, fontSize = 13.sp)
            else ChipWrap(ungrouped, removable = false) { }
            Spacer(Modifier.height(14.dp))
            Box(
                Modifier.height(44.dp).clip(RoundedCornerShape(50)).border(1.dp, P.chipBorder, RoundedCornerShape(50))
                    .clickNoRipple {
                        store.genreGroups.add(io.molly.music.data.GenreGroup("新的一類"))
                        refresh()
                    }.padding(horizontal = 16.dp),
                contentAlignment = Alignment.Center,
            ) { Text("＋ 新增一類", color = P.ink, fontSize = 15.sp) }
            Spacer(Modifier.height(30.dp))
        }
    }
    rename?.let { gi ->
        AlertDialog(
            onDismissRequest = { rename = null },
            containerColor = P.card,
            title = { Text("類別名稱", color = P.ink) },
            text = { LabeledField("名稱", renameText, { renameText = it }, "") },
            confirmButton = {
                TextButton(onClick = {
                    store.genreGroups.getOrNull(gi)?.name = renameText.trim().ifBlank { store.genreGroups[gi].name }
                    refresh(); rename = null
                }) { Text("儲存", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { rename = false.let { null } ; rename = null }) { Text("取消", color = P.ink) } },
        )
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ChipWrap(items: List<String>, removable: Boolean, onClick: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.forEach { m ->
            Box(
                Modifier.height(36.dp).clip(RoundedCornerShape(50)).background(P.pinkSoft).clickNoRipple { onClick(m) }.padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) { Text(if (removable) "$m ✕" else m, color = P.ink, fontSize = 13.sp) }
        }
    }
}
