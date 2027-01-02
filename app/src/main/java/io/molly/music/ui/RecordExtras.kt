package io.molly.music.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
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

private const val NETEASE_PACKAGE = "com.netease.cloudmusic"
private const val YOUTUBE_MUSIC_PACKAGE = "com.google.android.apps.youtube.music"
private const val YOUTUBE_PACKAGE = "com.google.android.youtube"

private fun youtubeVideoId(raw: String): String? {
    if (Regex("^[A-Za-z0-9_-]{11}$").matches(raw)) return raw
    return Regex("(?:[?&]v=|youtu\\.be/|/(?:shorts|embed|live)/)([A-Za-z0-9_-]{11})")
        .find(raw)?.groupValues?.get(1)
}

/** Only expose play when the player gave us an ID that has an unambiguous in-app destination. */
private fun recordPlayIntent(p: Play): Intent? {
    val id = p.mediaId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return when (p.app) {
        NETEASE_PACKAGE -> id.toLongOrNull()?.takeIf { it > 0L }?.let {
            Intent(Intent.ACTION_VIEW, Uri.parse("orpheus://song/$it")).setPackage(p.app)
        }
        YOUTUBE_MUSIC_PACKAGE -> youtubeVideoId(id)?.let {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://music.youtube.com/watch?v=$it")).setPackage(p.app)
        }
        YOUTUBE_PACKAGE -> youtubeVideoId(id)?.let {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://www.youtube.com/watch?v=$it")).setPackage(p.app)
        }
        else -> null
    }
}

private fun openRecord(ctx: Context, p: Play) {
    val intent = recordPlayIntent(p) ?: return
    var opened = runCatching {
        ctx.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    }.getOrDefault(false)
    // Some NetEase versions do not register the private scheme; its own HTTPS song page is equivalent.
    if (!opened && p.app == NETEASE_PACKAGE) {
        val id = p.mediaId?.trim()?.toLongOrNull()
        if (id != null && id > 0L) opened = runCatching {
            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://music.163.com/song?id=$id"))
                .setPackage(p.app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        }.getOrDefault(false)
    }
    if (!opened) android.widget.Toast.makeText(ctx, "未能打開${p.appLabel}", android.widget.Toast.LENGTH_SHORT).show()
}

@Composable
private fun RecordSheetHeader(p: Play, onPlay: (() -> Unit)?) {
    val art = rememberCover(p.artPath)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(88.dp)) {
            if (art != null) {
                Image(art, null, Modifier.size(88.dp).clip(RoundedCornerShape(16.dp)), contentScale = ContentScale.Crop)
            } else {
                Box(
                    Modifier.size(88.dp).clip(RoundedCornerShape(16.dp)).background(if (P.dark) MmDarkPink else P.pinkSoft),
                    contentAlignment = Alignment.Center,
                ) { Text("封面", color = P.sub, fontSize = 12.sp) }
            }
            Box(
                Modifier.align(Alignment.BottomEnd).offset(x = 8.dp, y = 8.dp).size(36.dp)
                    .clip(CircleShape).background(P.ink).border(2.dp, P.card, CircleShape),
                contentAlignment = Alignment.Center,
            ) { AppBadge(p.appLabel, p.app) }
        }
        Spacer(Modifier.width(18.dp))
        Column(Modifier.weight(1f)) {
            Text(p.title, color = P.ink, fontSize = 22.sp, fontWeight = FontWeight.Bold,
                maxLines = 2, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(3.dp))
            Text(listOf(p.artist, p.album).filter { it.isNotBlank() }.joinToString(" · "),
                color = P.sub, fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onPlay != null) {
            Spacer(Modifier.width(12.dp))
            Box(
                Modifier.size(44.dp).clip(CircleShape).background(P.ink).clickNoRipple(onPlay),
                contentAlignment = Alignment.Center,
            ) { MmIcon(io.molly.music.R.drawable.ic_mm_play, "播放", P.onInk, 19.dp) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GenrePickSheet(store: Store, p: Play, onDismiss: () -> Unit) {
    val state = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val ctx = LocalContext.current
    val savedGenres = store.rawGenres(p).flatMap { io.molly.music.data.splitGenreTags(it) }
        .filter { it.isNotBlank() && !it.equals("Unknown", ignoreCase = true) }.distinct()
    var editing by remember(p.id) { mutableStateOf(savedGenres.isEmpty()) }
    val picked = remember(p.id) {
        mutableStateListOf<String>().also { selected -> selected.addAll(savedGenres) }
    }
    var whole by remember { mutableStateOf(true) }
    var adding by remember { mutableStateOf(false) }
    var custom by remember { mutableStateOf("") }
    val allOptions = (store.genres + store.genreGroups.flatMap { it.members } +
        store.plays.flatMap { store.rawGenres(it) } + picked)
        .map { it.trim() }.filter { it.isNotEmpty() && !it.equals("Unknown", true) }.distinct()
    val grouped = store.genreGroups.map { group ->
        group.name to group.members.map { it.trim() }.filter { it in allOptions }.distinct()
    }.filter { it.first.isNotBlank() && it.second.isNotEmpty() }
    val groupedMembers = grouped.flatMap { it.second }.toSet()
    val others = allOptions.filter { option ->
        option !in groupedMembers && store.genreGroups.none { it.name == option }
    }
    val playIntent = recordPlayIntent(p)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = state, containerColor = P.card) {
        if (editing) {
            Column(Modifier.fillMaxWidth().fillMaxHeight(0.90f).padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                RecordSheetHeader(p, if (playIntent == null) null else ({ openRecord(ctx, p) }))
                Spacer(Modifier.height(18.dp))
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                    grouped.forEach { (label, options) ->
                        Text(label, color = P.sub, fontSize = 13.sp)
                        Spacer(Modifier.height(10.dp))
                        Flowish(options, picked, onToggle = { g -> if (g in picked) picked.remove(g) else picked.add(g) })
                        Spacer(Modifier.height(22.dp))
                    }
                    Text("其他", color = P.sub, fontSize = 13.sp)
                    Spacer(Modifier.height(10.dp))
                    Flowish(
                        others, picked,
                        onToggle = { g -> if (g in picked) picked.remove(g) else picked.add(g) },
                        trailing = {
                            Box(
                                Modifier.height(44.dp).clip(RoundedCornerShape(22.dp))
                                    .dashedBorder(1.dp, P.faint, 22.dp)
                                    .clickNoRipple { adding = true }.padding(horizontal = 17.dp),
                                contentAlignment = Alignment.Center,
                            ) { Text("＋ 新標籤", color = P.sub, fontSize = 15.sp) }
                        },
                    )
                    Spacer(Modifier.height(8.dp))
                }
                Row(
                    Modifier.heightIn(min = 44.dp).clickNoRipple { whole = !whole },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CheckBox(whole)
                    Spacer(Modifier.width(10.dp))
                    Text("同一首歌都用這些標籤", color = P.ink, fontSize = 14.sp)
                }
                Spacer(Modifier.height(8.dp))
                BlackButton("儲存（${picked.size}）", {
                    store.setManualGenres(p.id, picked.toList(), whole)
                    onDismiss()
                }, enabled = picked.isNotEmpty())
            }
        } else {
            Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(bottom = 24.dp)) {
                RecordSheetHeader(p, if (playIntent == null) null else ({ openRecord(ctx, p) }))
                Spacer(Modifier.height(22.dp))
                androidx.compose.foundation.layout.FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    savedGenres.forEach { g ->
                        Box(
                            Modifier.height(36.dp).clip(RoundedCornerShape(18.dp))
                                .background(if (P.dark) MmDarkPink else P.pinkSoft).padding(horizontal = 15.dp),
                            contentAlignment = Alignment.Center,
                        ) { Text(g, color = P.ink, fontSize = 14.sp) }
                    }
                }
                Spacer(Modifier.height(22.dp))
                OutlineButton("編輯曲風", { editing = true })
            }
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Flowish(
    options: List<String>,
    picked: List<String>,
    onToggle: (String) -> Unit,
    trailing: (@Composable () -> Unit)? = null,
) {
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { g ->
            Pill(g, g in picked, { onToggle(g) }, hPad = 16.dp)
        }
        trailing?.invoke()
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
