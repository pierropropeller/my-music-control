package io.molly.music.ui
import kotlin.math.roundToInt
import io.molly.music.Nav
import io.molly.music.Screen

import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import io.molly.music.data.Playlist
import io.molly.music.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

@Composable
fun rememberCover(path: String?): ImageBitmap? {
    return remember(path) {
        if (path == null) null else runCatching { BitmapFactory.decodeFile(path)?.asImageBitmap() }.getOrNull()
    }
}

private val playlistLinkScheme = Regex("^[A-Za-z][A-Za-z0-9+.-]*://")

fun openLink(ctx: android.content.Context, link: String) {
    if (link.isBlank()) return
    val trimmed = link.trim()
    val url = if (playlistLinkScheme.containsMatchIn(trimmed)) trimmed else "https://$trimmed"
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

@Composable
fun PlaylistsScreen(store: Store, nav: Nav) {
    val ctx = LocalContext.current
    var filter by remember { mutableStateOf<String?>(null) }
    val v = store.version
    val tabs = remember(v) { listOf<String?>(null) + store.playlistTags() }
    val list = store.playlists.filter { filter == null || it.genres.contains(filter) }
    val drag = rememberDragState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 18.dp, top = 18.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("歌單", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = P.ink, modifier = Modifier.weight(1f))
                Box(
                    Modifier.size(48.dp).clip(CircleShape).background(P.pinkSoft).clickNoRipple { store.playlistGrid = !store.playlistGrid; store.touch() },
                    contentAlignment = Alignment.Center
                ) {
                    MmIcon(if (store.playlistGrid) io.molly.music.R.drawable.ic_mm_view_list else io.molly.music.R.drawable.ic_mm_view_grid, "切換排列", P.ink, 24.dp)
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    tabs.forEach { t -> Pill(t ?: "全部", filter == t, { filter = t }, hPad = 16.dp, borderColor = P.ink) }
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    Modifier.size(44.dp).clip(CircleShape).border(1.5.dp, P.ink, CircleShape).clickNoRipple { nav.push(Screen.PlaylistTags) },
                    contentAlignment = Alignment.Center,
                ) { MmIcon(io.molly.music.R.drawable.ic_mm_edit, "管理標籤", P.ink, 22.dp) }
            }
            Spacer(Modifier.height(14.dp))
            if (store.playlists.isEmpty()) {
                Box(Modifier.fillMaxSize().padding(bottom = 100.dp), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Vinyl(120.dp, CoverColors[0], "headphones")
                        Spacer(Modifier.height(18.dp))
                        Text("還沒有歌單", color = P.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(8.dp))
                        Text("貼上歌單連結，場景就能自動播放。", color = P.sub, fontSize = 14.sp)
                        Spacer(Modifier.height(4.dp))
                        Text("點右下角 ＋ 新增。", color = P.sub, fontSize = 14.sp)
                    }
                }
            } else if (store.playlistGrid) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
                    list.chunked(3).forEach { row ->
                        Row(Modifier.fillMaxWidth()) {
                            row.forEach { p ->
                                Column(
                                    run {
                                        val idx = list.indexOfFirst { it.id == p.id }
                                        val colW = with(density) { 120.dp.toPx() }
                                        val rowH = with(density) { 160.dp.toPx() }
                                        Modifier.weight(1f)
                                            .reorderSlot(p.id, idx, drag, colW, rowH, cols = 3)
                                            .longPressReorder(p.id, idx, list.size, drag, colW, rowH, cols = 3) { from, to ->
                                                store.movePlaylist(list[from].id, list[to].id)
                                            }
                                    }
                                        .clip(RoundedCornerShape(16.dp)).clickNoRipple { nav.push(Screen.EditPlaylist(p.id)) }.padding(vertical = 10.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box {
                                        Vinyl(104.dp, CoverColors[p.color % CoverColors.size], p.icon, rememberCover(p.coverPath))
                                        if (p.link.isNotBlank()) {
                                            Box(Modifier.align(Alignment.BottomEnd).offset(x = 2.dp, y = 2.dp)) {
                                                PlayJump(true) { openLink(ctx, p.link) }
                                            }
                                        }
                                    }
                                    Spacer(Modifier.height(10.dp))
                                    Text(p.name, color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
                                    Spacer(Modifier.height(3.dp))
                                    Text(p.genres.joinToString(" · "), color = P.sub, fontSize = 13.sp, textAlign = TextAlign.Center)
                                }
                            }
                            repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                    Spacer(Modifier.height(190.dp))
                }
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp)) {
                    list.forEach { p ->
                        Row(
                            run {
                                val idx = list.indexOfFirst { it.id == p.id }
                                val h = with(density) { 88.dp.toPx() }
                                Modifier.fillMaxWidth()
                                    .reorderSlot(p.id, idx, drag, 0f, h)
                                    .longPressReorder(p.id, idx, list.size, drag, 0f, h) { from, to ->
                                        store.movePlaylist(list[from].id, list[to].id)
                                    }
                            }
                                .clickNoRipple { nav.push(Screen.EditPlaylist(p.id)) }.padding(vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Vinyl(64.dp, CoverColors[p.color % CoverColors.size], p.icon, rememberCover(p.coverPath))
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.name, color = P.ink, fontSize = 18.sp, fontWeight = FontWeight.SemiBold)
                                Spacer(Modifier.height(3.dp))
                                Text(p.genres.joinToString(" · "), color = P.sub, fontSize = 13.sp)
                            }
                            if (p.link.isNotBlank()) {
                                PlayJump(p.link.isNotBlank(), framed = false) { openLink(ctx, p.link) }
                            }
                        }
                        HairLine()
                    }
                    Spacer(Modifier.height(190.dp))
                }
            }
        }
        AddFab({ nav.push(Screen.EditPlaylist(null)) }, Modifier.align(androidx.compose.ui.Alignment.BottomEnd).padding(end = 22.dp, bottom = 128.dp))
    }
}

private data class FetchedPlaylistMetadata(val coverPath: String, val title: String?)

private fun htmlAttribute(tag: String, name: String): String? =
    Regex("\\b${Regex.escape(name)}\\s*=\\s*([\"'])(.*?)\\1", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
        .find(tag)?.groupValues?.get(2)

private fun htmlMetaContent(html: String, key: String): String? {
    return Regex("<meta\\b[^>]*>", RegexOption.IGNORE_CASE).findAll(html).firstNotNullOfOrNull { match ->
        val tag = match.value
        val metaKey = htmlAttribute(tag, "property") ?: htmlAttribute(tag, "name")
        if (metaKey.equals(key, ignoreCase = true)) htmlAttribute(tag, "content") else null
    }
}

private fun cleanHtmlText(raw: String?): String? {
    val text = raw?.let { android.text.Html.fromHtml(it, android.text.Html.FROM_HTML_MODE_LEGACY).toString() }
        ?.replace(Regex("\\s+"), " ")?.trim()
    return text?.takeIf { it.isNotEmpty() }
}

private fun cleanPlaylistTitle(raw: String?, pageUrl: URL): String? {
    val text = cleanHtmlText(raw) ?: return null
    val host = pageUrl.host.orEmpty()
    val isNetease = host.equals("music.163.com", ignoreCase = true) || host.endsWith(".music.163.com", ignoreCase = true)
    if (!isNetease) return text
    return text.replace(Regex("\\s+-\\s+(?:歌单|歌單)\\s+-\\s+(?:网易云音乐|網易雲音樂)$"), "")
        .trim().takeIf { it.isNotEmpty() }
}

/** Read a playlist cover and its public title; the title is offered only when the name is blank. */
private suspend fun fetchPlaylistMetadata(ctx: android.content.Context, link: String): FetchedPlaylistMetadata? = withContext(Dispatchers.IO) {
    try {
        val neteaseId = Regex("^orpheus://playlist/([0-9]+)/?(?:[?#].*)?$", RegexOption.IGNORE_CASE)
            .matchEntire(link.trim())?.groupValues?.get(1)
        val url = when {
            neteaseId != null -> "https://y.music.163.com/m/playlist?id=$neteaseId"
            link.startsWith("http") -> link
            else -> "https://$link"
        }
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.connectTimeout = 8000; conn.readTimeout = 8000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android) MollyMusic/0.1.0")
        val html = conn.inputStream.bufferedReader().use { it.readText() }
        val rawTitle = htmlMetaContent(html, "og:title")
            ?: Regex("<title\\b[^>]*>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(html)?.groupValues?.get(1)
        val title = cleanPlaylistTitle(rawTitle, conn.url)
        val img = cleanHtmlText(htmlMetaContent(html, "og:image")) ?: return@withContext null
        val ic = URL(conn.url, img).openConnection() as HttpURLConnection
        ic.connectTimeout = 8000; ic.readTimeout = 8000
        val bytes = ic.inputStream.use { it.readBytes() }
        if (BitmapFactory.decodeByteArray(bytes, 0, bytes.size) == null) return@withContext null
        val f = File(ctx.filesDir, "cover_fetch_${System.currentTimeMillis()}.img")
        f.writeBytes(bytes)
        FetchedPlaylistMetadata(f.absolutePath, title)
    } catch (e: Exception) { null }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditPlaylistScreen(store: Store, nav: Nav, id: String?) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val existing = id?.let { store.playlist(it) }
    val isNew = existing == null
    var name by remember { mutableStateOf(existing?.name ?: "") }
    var link by remember { mutableStateOf(existing?.link ?: "") }
    val genres = remember { mutableStateListOf<String>().also { it.addAll(existing?.genres ?: emptyList()) } }
    val genreChoices = remember { mutableStateListOf<String>().also { it.addAll(((existing?.genres ?: emptyList()) + store.genres).distinct()) } }
    var color by remember { mutableIntStateOf(existing?.color ?: 0) }
    var icon by remember { mutableStateOf(existing?.icon ?: "headphones") }
    var cover by remember { mutableStateOf(existing?.coverPath) }
    var pendingCover by remember { mutableStateOf<String?>(null) }
    var pendingTitle by remember { mutableStateOf<String?>(null) }
    var fetchFailed by remember { mutableStateOf(false) }
    var fetching by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var tagDialog by remember { mutableStateOf(false) }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val f = File(ctx.filesDir, "cover_pick_${System.currentTimeMillis()}.img")
            runCatching { ctx.contentResolver.openInputStream(uri)?.use { input -> f.outputStream().use { input.copyTo(it) } } }
            if (f.exists() && f.length() > 0) pendingCover = f.absolutePath
        }
    }
    fun pick() = picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
    fun tryFetch() {
        if (link.isBlank() || fetching) return
        fetching = true; fetchFailed = false
        scope.launch {
            val result = fetchPlaylistMetadata(ctx, link.trim())
            fetching = false
            if (result != null) {
                pendingCover = result.coverPath
                pendingTitle = result.title
            } else {
                pendingTitle = null
                fetchFailed = true
            }
        }
    }

    var lastAuto by remember { mutableStateOf(existing?.link ?: "") }
    LaunchedEffect(link) {
        val t = link.trim()
        if (t.isBlank() || t == lastAuto) return@LaunchedEffect
        kotlinx.coroutines.delay(700)
        if (link.trim() != t) return@LaunchedEffect
        lastAuto = t
        tryFetch()
    }

    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().imePadding()) {
        // 編輯歌單 in the mockup has no 儲存 button, so edits are saved when leaving the page.
        fun leave() {
            if (!isNew && existing != null) {
                existing.name = name.trim().ifBlank { existing.name }
                existing.link = link.trim(); existing.genres = genres.toMutableList(); existing.color = color; existing.icon = icon; existing.coverPath = cover
                store.touch()
            }
            nav.pop()
        }
        androidx.activity.compose.BackHandler(enabled = !isNew) { leave() }
        PageHeader(if (isNew) "新增歌單" else "編輯歌單", { leave() })
        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.height(6.dp))
            if (cover != null) {
                Vinyl(170.dp, CoverColors[color % CoverColors.size], icon, rememberCover(cover))
                Spacer(Modifier.height(16.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(50)).background(P.ink).clickNoRipple { pick() }, contentAlignment = Alignment.Center) {
                        Text("替換封面", color = P.onInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Box(Modifier.weight(1f).height(50.dp).clip(RoundedCornerShape(50)).border(1.2.dp, P.chipBorder, RoundedCornerShape(50)).clickNoRipple { cover = null }, contentAlignment = Alignment.Center) {
                        Text("移除封面", color = P.ink, fontSize = 16.sp)
                    }
                }
            } else {
                Vinyl(170.dp, CoverColors[color % CoverColors.size], icon, null, uploadBadge = true, onUpload = { pick() })
                Spacer(Modifier.height(18.dp))
                Column(Modifier.fillMaxWidth()) {
                    SectionLabel("底色")
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CoverColors.forEachIndexed { i, c ->
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .then(if (i == color) Modifier.border(2.dp, P.ink, CircleShape) else Modifier)
                                    .padding(5.dp).clip(CircleShape).background(c)
                                    .border(1.dp, P.ink, CircleShape).clickNoRipple { color = i }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SectionLabel("圖標")
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        CoverIcons.forEach { ic ->
                            val sel = ic == icon
                            Box(
                                Modifier.size(48.dp).clip(CircleShape)
                                    .then(if (sel) Modifier.border(2.dp, P.ink, CircleShape) else Modifier)
                                    .clickNoRipple { icon = ic },
                                contentAlignment = Alignment.Center
                            ) { MmIcon(coverIconRes(ic), ic, P.ink, 24.dp) }
                        }
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            LabeledField("名稱", name, { name = it }, if (isNew) "輸入歌單名稱" else "")
            Spacer(Modifier.height(12.dp))
            LabeledField("連結", link, { link = it; fetchFailed = false }, "貼上歌單連結", trailing = {
                Box(Modifier.size(46.dp).clip(CircleShape).background(P.ink).clickNoRipple { tryFetch() }, contentAlignment = Alignment.Center) {
                    if (fetching) CircularProgressIndicator(Modifier.size(20.dp), color = P.onInk, strokeWidth = 2.dp)
                    else MmIcon(io.molly.music.R.drawable.ic_mm_refresh, "讀取封面", P.onInk, 24.dp)
                }
            })
            if (fetchFailed) {
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Outlined.Info, null, tint = P.danger, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("讀不到封面，按右邊再試", color = P.danger, fontSize = 14.sp)
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(Modifier.fillMaxWidth()) {
                SectionLabel("曲風")
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    genreChoices.forEach { g ->
                        val sel = g in genres
                        Pill(g, sel, {
                            if (sel) genres.remove(g) else genres.add(g)
                        }, hPad = 16.dp, borderColor = P.ink)
                    }
                    Box(Modifier.height(44.dp).clip(RoundedCornerShape(50)).border(1.5.dp, P.ink, RoundedCornerShape(50)).clickNoRipple { tagDialog = true }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                        Text("＋ 加標籤", color = P.ink, fontSize = 15.sp)
                    }
                }
            }
            Spacer(Modifier.height(26.dp))
            if (isNew) {
                BlackButton("儲存", {
                    val p = Playlist(store.newId(), name.trim().ifBlank { "未命名歌單" }, link.trim(), genres.toMutableList(), color, icon, cover)
                    store.playlists.add(p); store.touch(); nav.pop()
                })
            } else {
                OutlineButton("刪除歌單", { confirmDelete = true }, color = P.danger)
            }
            Spacer(Modifier.height(30.dp))
        }
    }

    if (pendingCover != null) {
        Dialog(onDismissRequest = { pendingCover = null; pendingTitle = null }) {
            Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(P.card).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("讀到一張封面", color = P.ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(18.dp))
                Vinyl(190.dp, CoverColors[color % CoverColors.size], icon, rememberCover(pendingCover), labelText = if (rememberCover(pendingCover) == null) "讀到的圖片" else null)
                Spacer(Modifier.height(22.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Box(Modifier.height(48.dp).clip(RoundedCornerShape(50)).border(1.2.dp, P.chipBorder, RoundedCornerShape(50)).clickNoRipple { pendingCover = null; pendingTitle = null }.padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
                        Text("取消", color = P.ink, fontSize = 16.sp)
                    }
                    Box(Modifier.height(48.dp).clip(RoundedCornerShape(50)).background(P.ink).clickNoRipple {
                        cover = pendingCover
                        pendingTitle?.trim()?.takeIf { it.isNotEmpty() }?.let { fetchedTitle ->
                            if (name.isBlank()) name = fetchedTitle
                        }
                        pendingCover = null
                        pendingTitle = null
                        fetchFailed = false
                    }.padding(horizontal = 26.dp), contentAlignment = Alignment.Center) {
                        Text("確認上載", color = P.onInk, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false }, containerColor = P.card,
            title = { Text("刪除歌單", color = P.ink) },
            text = { Text("刪除「${existing?.name}」？用到它的場景時段會變成未選歌單。", color = P.ink) },
            confirmButton = {
                TextButton(onClick = {
                    store.playlists.removeAll { it.id == id }
                    store.scenes.forEach { s -> s.slots.forEach { if (it.playlistId == id) it.playlistId = null } }
                    store.touch(); confirmDelete = false; nav.pop()
                }) { Text("刪除", color = P.danger) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("取消", color = P.ink) } }
        )
    }
    if (tagDialog) {
        var custom by remember { mutableStateOf("") }
        val options = (store.genres + store.playlists.flatMap { it.genres }).distinct().filter { it !in genres }
        AlertDialog(
            onDismissRequest = { tagDialog = false }, containerColor = P.card,
            title = { Text("加標籤", color = P.ink) },
            text = {
                Column {
                    options.forEach { g ->
                        Text(g, color = P.ink, fontSize = 16.sp, modifier = Modifier.fillMaxWidth().clickNoRipple { if (g !in genreChoices) genreChoices.add(g); tagDialog = false }.padding(vertical = 10.dp))
                    }
                    Spacer(Modifier.height(6.dp))
                    LabeledField("新標籤", custom, { custom = it }, "輸入曲風")
                }
            },
            confirmButton = { TextButton(onClick = { if (custom.isNotBlank()) { val t = custom.trim(); if (t !in genreChoices) genreChoices.add(t); if (t !in store.genres) store.genres.add(t) }; tagDialog = false }) { Text("加入", color = P.ink) } },
            dismissButton = { TextButton(onClick = { tagDialog = false }) { Text("取消", color = P.ink) } }
        )
    }
}

@Composable
fun LabeledField(label: String, value: String, onChange: (String) -> Unit, placeholder: String, trailing: (@Composable () -> Unit)? = null) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 82.dp).clip(shape)
            // Every field shares the mockup contract: transparent, gray at rest, black on focus.
            .border(if (focused) 1.5.dp else 1.dp, if (focused) P.ink else P.chipBorder, shape)
            .padding(start = 18.dp, end = 12.dp, top = 14.dp, bottom = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(label, color = P.sub, fontSize = 12.sp, lineHeight = 16.sp)
            Spacer(Modifier.height(6.dp))
            Box {
                if (value.isEmpty()) Text(placeholder, color = P.faint, fontSize = 17.sp, lineHeight = 24.sp)
                BasicTextField(
                    value, onChange, singleLine = true,
                    textStyle = TextStyle(color = P.ink, fontSize = 17.sp, lineHeight = 24.sp),
                    cursorBrush = SolidColor(P.ink),
                    modifier = Modifier.fillMaxWidth().onFocusChanged { focused = it.isFocused },
                )
            }
        }
        trailing?.invoke()
    }
}
