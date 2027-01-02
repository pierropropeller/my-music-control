package io.molly.music.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import kotlin.math.roundToInt
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.Nav
import io.molly.music.data.Play
import io.molly.music.data.Store
import kotlinx.coroutines.delay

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
    val picked = remember {
        mutableStateListOf<String>().also { selected ->
            selected.addAll(store.rawGenres(p).flatMap { io.molly.music.data.splitGenreTags(it) }
                .filter { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }.distinct())
        }
    }
    var whole by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val options = (store.genres + store.genreGroups.map { it.name } + store.plays.flatMap { store.rawGenres(it) }.filter { it.isNotBlank() && it != "Unknown" }).distinct()
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card) {
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp).verticalScroll(rememberScrollState())) {
            Text(p.title, color = P.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
            Text("${p.artist} · 曲風：${p.genre.ifBlank { "unknown" }}，可選多個", color = P.sub, fontSize = 14.sp)
            Spacer(Modifier.height(14.dp))
            Flowish(options, picked) { g ->
                if (g in picked) picked.remove(g) else picked.add(g)
            }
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
                Text("同一首歌以後都用這些標籤。", color = P.sub, fontSize = 13.sp)
            }
            Spacer(Modifier.height(16.dp))
            BlackButton("儲存", {
                store.setManualGenres(p.id, picked.toList(), whole)
                onDismiss()
            }, enabled = picked.isNotEmpty())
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
                        if (t !in picked) picked.add(t)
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
private fun Flowish(options: List<String>, picked: List<String>, onToggle: (String) -> Unit) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { g ->
            Pill(g, g in picked, { onToggle(g) }, hPad = 16.dp)
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun GenreGroupsScreen(store: Store, nav: Nav) {
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++; store.touch() }
    tick
    var rename by remember { mutableStateOf<Int?>(null) }
    var renameText by remember { mutableStateOf("") }
    var addingGroup by remember { mutableStateOf(false) }
    var newGroupName by remember { mutableStateOf("") }
    var dragging by remember { mutableStateOf<String?>(null) }
    var dragPosition by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val dropBounds = remember { mutableStateMapOf<Int, androidx.compose.ui.geometry.Rect>() }
    val scrollState = rememberScrollState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var scrollViewport by remember { mutableStateOf(androidx.compose.ui.geometry.Rect.Zero) }
    val grouped = store.genreGroups.flatMap { it.members }.toSet()
    val ungrouped = (store.plays.flatMap { store.rawGenres(it) } + store.genres)
        .map { it.trim() }
        .filter { it.isNotEmpty() && it != "Unknown" && it !in grouped && store.genreGroups.none { g -> g.name == it } }
        .distinct()
    val outline = Color(0xFFA39DA0)
    val descriptionColor = if (P.dark) P.sub else Color(0xFF6B5A5F)

    fun finishDrag() {
        val label = dragging ?: return
        val target = dropBounds.entries.firstOrNull { it.value.contains(dragPosition) }?.key
        if (target != null) {
            store.genreGroups.forEach { group ->
                group.members = group.members.filterNot { it.equals(label, ignoreCase = true) }
            }
            store.genreGroups.getOrNull(target)?.let { group ->
                group.members = (group.members + label).distinct()
            }
            refresh()
        }
        dragging = null
    }

    // Keep scrolling while a dragged pill is held at either edge, even if the finger is stationary.
    LaunchedEffect(dragging) {
        if (dragging == null) return@LaunchedEffect
        val edge = with(density) { 88.dp.toPx() }
        val step = with(density) { 10.dp.toPx() }
        while (true) {
            val top = scrollViewport.top + edge
            val bottom = scrollViewport.bottom - edge
            val amount = when {
                scrollViewport == androidx.compose.ui.geometry.Rect.Zero -> 0f
                dragPosition.y < top -> -step
                dragPosition.y > bottom -> step
                else -> 0f
            }
            if (amount != 0f) scrollState.scrollBy(amount)
            delay(16)
        }
    }

    Box(Modifier.fillMaxSize().background(P.bg)) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            PageHeader("歸類標籤", { nav.pop() })
            Column(
                Modifier.fillMaxSize().verticalScroll(scrollState)
                    .onGloballyPositioned { scrollViewport = it.boundsInRoot() }
                    .padding(horizontal = 20.dp)
            ) {
                Text("把識別到的細標籤併成一類，記錄頁只顯示大類。", color = descriptionColor, fontSize = 13.sp)
                Spacer(Modifier.height(12.dp))
                store.genreGroups.forEachIndexed { gi, g ->
                    val empty = g.members.isEmpty()
                    val highlighted = dragging != null && dropBounds[gi]?.contains(dragPosition) == true
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(20.dp))
                            .onGloballyPositioned { dropBounds[gi] = it.boundsInRoot() }
                            .then(
                                if (empty) Modifier.dashedBorder(1.5.dp, if (highlighted) P.ink else outline, 20.dp)
                                else Modifier.border(1.5.dp, if (highlighted) P.ink else outline, RoundedCornerShape(20.dp))
                            )
                            .then(if (highlighted) Modifier.background(P.pinkSoft.copy(alpha = 0.55f)) else Modifier)
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(g.name, color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                            Box(Modifier.size(36.dp).clickNoRipple {
                                if (empty) {
                                    store.genreGroups.removeAt(gi)
                                    refresh()
                                } else {
                                    rename = gi
                                    renameText = g.name
                                }
                            }, contentAlignment = Alignment.Center) {
                                if (empty) Text("✕", color = P.ink, fontSize = 15.sp)
                                else MmIcon(io.molly.music.R.drawable.ic_mm_edit, "改名", P.ink, 20.dp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        if (empty) {
                            Text("空的組：拖標籤進來。記錄頁不顯示，按 ✕ 可刪掉。", color = descriptionColor, fontSize = 12.sp, lineHeight = 19.sp)
                        } else {
                            androidx.compose.foundation.layout.FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                g.members.forEach { member ->
                                    Box(
                                        Modifier.height(36.dp).clip(RoundedCornerShape(18.dp)).background(P.backBg)
                                            .clickNoRipple {
                                                g.members = g.members - member
                                                refresh()
                                            }.padding(horizontal = 12.dp),
                                        contentAlignment = Alignment.Center,
                                    ) { Text("$member  ✕", color = P.ink, fontSize = 13.sp, maxLines = 1) }
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                }
                Spacer(Modifier.height(2.dp))
                Text("還沒歸類（拖進上面的組）", color = P.ink, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                if (ungrouped.isEmpty()) {
                    Text("沒有未歸類的標籤", color = descriptionColor, fontSize = 13.sp)
                } else {
                    androidx.compose.foundation.layout.FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        ungrouped.forEach { label ->
                            key(label) {
                                var origin by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                                Box(
                                    Modifier.onGloballyPositioned { origin = it.boundsInRoot().topLeft }
                                        .pointerInput(label) {
                                            detectDragGesturesAfterLongPress(
                                                onDragStart = { start ->
                                                    dragging = label
                                                    dragPosition = origin + start
                                                },
                                                onDragEnd = { finishDrag() },
                                                onDragCancel = { dragging = null },
                                                onDrag = { change, amount ->
                                                    change.consume()
                                                    dragPosition += amount
                                                },
                                            )
                                        }
                                ) { UngroupedGenreChip(label) }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(14.dp))
                Row(Modifier.fillMaxWidth()) {
                    Box(
                        Modifier.height(44.dp).clip(RoundedCornerShape(22.dp)).border(1.dp, P.ink, RoundedCornerShape(22.dp))
                            .clickNoRipple {
                                newGroupName = ""
                                addingGroup = true
                            }.padding(horizontal = 16.dp),
                        contentAlignment = Alignment.Center,
                    ) { Text("＋ 新增一類", color = P.ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold) }
                }
                Spacer(Modifier.height(30.dp))
            }
        }
        dragging?.let { label ->
            Box(
                Modifier.offset {
                    androidx.compose.ui.unit.IntOffset(
                        (dragPosition.x - 44f).roundToInt(),
                        (dragPosition.y - 28f).roundToInt(),
                    )
                }.zIndex(20f)
            ) {
                Box(Modifier.clip(RoundedCornerShape(20.dp)).background(P.bg)) { UngroupedGenreChip(label) }
            }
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
                    refresh()
                    rename = null
                }) { Text("儲存", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("取消", color = P.ink) } },
        )
    }
    if (addingGroup) {
        AlertDialog(
            onDismissRequest = { addingGroup = false },
            containerColor = P.card,
            title = { Text("新增一類", color = P.ink, fontWeight = FontWeight.Bold) },
            text = { LabeledField("類別名稱", newGroupName, { newGroupName = it }, "例如 輕音樂") },
            confirmButton = {
                TextButton(
                    onClick = {
                        val name = newGroupName.trim()
                        if (name.isNotEmpty()) {
                            store.genreGroups.add(io.molly.music.data.GenreGroup(name))
                            refresh()
                            addingGroup = false
                        }
                    },
                    enabled = newGroupName.isNotBlank(),
                ) { Text("新增", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { addingGroup = false }) { Text("取消", color = P.ink) } },
        )
    }
}

@Composable
private fun UngroupedGenreChip(label: String) {
    Box(
        Modifier.height(40.dp).dashedBorder(1.5.dp, P.ink, 20.dp).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(label, color = P.ink, fontSize = 13.sp, maxLines = 1) }
}
