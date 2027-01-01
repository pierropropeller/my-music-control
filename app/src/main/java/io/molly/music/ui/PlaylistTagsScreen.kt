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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.Nav
import io.molly.music.data.Store
import kotlin.math.roundToInt

@Composable
fun PlaylistTagsScreen(store: Store, nav: Nav) {
    var tick by remember { mutableIntStateOf(0) }
    fun refresh() { tick++; store.touch() }
    tick
    val tags = store.playlistTags()
    val drag = rememberDragState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    var rename by remember { mutableStateOf<String?>(null) }
    var renameText by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(false) }
    var addText by remember { mutableStateOf("") }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("管理標籤", { nav.pop() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text("刪掉標籤不會刪歌單，只是拿掉分類。", color = P.sub, fontSize = 14.sp)
            Spacer(Modifier.height(8.dp))
            tags.forEach { tag ->
                val count = store.playlists.count { tag in it.genres }
                Row(
                    run {
                        val idx = tags.indexOf(tag)
                        val h = with(density) { 64.dp.toPx() }
                        Modifier.fillMaxWidth()
                            .reorderSlot(tag, idx, drag, 0f, h)
                            .longPressReorder(tag, idx, tags.size, drag, 0f, h) { from, to ->
                                val order = tags.toMutableList()
                                val item = order.removeAt(from)
                                order.add(to, item)
                                store.genres.clear()
                                store.genres.addAll(order + store.genres.filter { it !in order })
                                store.touch()
                            }
                    }.padding(vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MmIcon(io.molly.music.R.drawable.ic_mm_drag_handle, "拖動排序", P.sub, 20.dp, Modifier.padding(end = 12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(tag, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                        Text("$count 張歌單", color = P.sub, fontSize = 13.sp)
                    }
                    MmIcon(io.molly.music.R.drawable.ic_mm_edit, "改名", P.ink, 20.dp, Modifier.clickNoRipple { rename = tag; renameText = tag }.padding(8.dp))
                    MmIcon(io.molly.music.R.drawable.ic_mm_delete, "刪除標籤", P.danger, 20.dp, Modifier.clickNoRipple {
                        store.playlists.forEach { it.genres.remove(tag) }
                        store.genres.remove(tag)
                        refresh()
                    }.padding(8.dp))
                }
                HairLine()
            }
            Spacer(Modifier.height(16.dp))
            OutlineButton("＋ 新增標籤", { adding = true })
            Spacer(Modifier.height(24.dp))
        }
    }
    rename?.let { old ->
        AlertDialog(
            onDismissRequest = { rename = null }, containerColor = P.card,
            title = { Text("標籤名稱", color = P.ink) },
            text = { LabeledField("名稱", renameText, { renameText = it }, "") },
            confirmButton = {
                TextButton(onClick = {
                    val t = renameText.trim()
                    if (t.isNotEmpty() && t != old) {
                        val i = store.genres.indexOf(old)
                        if (i >= 0) store.genres[i] = t else store.genres.add(t)
                        store.playlists.forEach { pl ->
                            val gi = pl.genres.indexOf(old)
                            if (gi >= 0) pl.genres[gi] = t
                        }
                        refresh()
                    }
                    rename = null
                }) { Text("儲存", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { rename = null }) { Text("取消", color = P.ink) } },
        )
    }
    if (adding) {
        AlertDialog(
            onDismissRequest = { adding = false }, containerColor = P.card,
            title = { Text("新增標籤", color = P.ink) },
            text = { LabeledField("名稱", addText, { addText = it }, "") },
            confirmButton = {
                TextButton(onClick = {
                    val t = addText.trim()
                    if (t.isNotEmpty() && t !in store.genres) store.genres.add(t)
                    refresh(); adding = false; addText = ""
                }) { Text("加入", color = P.ink) }
            },
            dismissButton = { TextButton(onClick = { adding = false }) { Text("取消", color = P.ink) } },
        )
    }
}
