package io.molly.music.ui
import io.molly.music.Nav
import io.molly.music.Screen

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationManagerCompat
import io.molly.music.BuildConfig
import io.molly.music.capture.MediaListenerService
import io.molly.music.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File

@Composable
fun SettingsScreen(store: Store, nav: Nav) {
    val ctx = LocalContext.current
    var resumeTick by remember { mutableIntStateOf(0) }
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(lifecycle) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e -> if (e == androidx.lifecycle.Lifecycle.Event.ON_RESUME) resumeTick++ }
        lifecycle.lifecycle.addObserver(obs)
        onDispose { lifecycle.lifecycle.removeObserver(obs) }
    }
    val notifAccess = remember(resumeTick) { MediaListenerService.hasAccess(ctx) }
    val notifPost = remember(resumeTick) { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val locOk = remember(resumeTick) {
        androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.ACCESS_FINE_LOCATION) == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
    val nearbyOk = remember(resumeTick) {
        if (android.os.Build.VERSION.SDK_INT >= 31)
            androidx.core.content.ContextCompat.checkSelfPermission(ctx, android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
        else true
    }
    val usesNotify = store.scenes.any { s ->
        if (!s.enabled) return@any false
        val pls = s.slots.mapNotNull { store.playlist(it.playlistId) }
        if (pls.isEmpty()) return@any false
        // Same rules as NotificationsScreen preview / SceneMonitorService.trigger().
        store.notifPrompt || pls.any { it.link.isBlank() } ||
            (s.deviceNames().isNotEmpty() && s.noBt == "notify")
    }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding().verticalScroll(rememberScrollState())) {
        Text("設定", fontSize = 32.sp, fontWeight = FontWeight.Bold, color = P.ink, modifier = Modifier.padding(start = 22.dp, top = 22.dp, bottom = 14.dp))
        if (!notifAccess || !notifPost || !locOk || !nearbyOk) {
            Column(Modifier.padding(horizontal = 20.dp).fillMaxWidth().clip(RoundedCornerShape(18.dp)).border(1.2.dp, P.ink, RoundedCornerShape(18.dp)).padding(horizontal = 16.dp)) {
                if (!notifAccess) PermRow("通知使用權", "未開啟，記不到播放紀錄") {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
                if (!notifPost) PermRow("發送通知", "未開啟，收不到播放提示") {
                    if (android.os.Build.VERSION.SDK_INT >= 33) nav.requestNotifPermission()
                    else ctx.startActivity(Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName))
                }
                if (!locOk) PermRow("定位（一律允許）", "讀 Wi‑Fi 名稱要用") {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
                }
                if (!nearbyOk) PermRow("附近裝置", "找藍牙耳機、喇叭和 Wi‑Fi") {
                    ctx.startActivity(Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}")))
                }
            }
            Spacer(Modifier.height(10.dp))
        }
        Column(Modifier.padding(horizontal = 22.dp)) {
            SettingsItem(Icons.Outlined.PersonOutline, "帳號", "登入音樂 app") { nav.push(Screen.Account) }
            HairLine()
            SettingsItem(Icons.Outlined.Sync, "同步和備份", "匯出資料") { nav.push(Screen.Sync) }
            HairLine()
            if (usesNotify) {
                SettingsItem(Icons.Outlined.NotificationsNone, "通知", "通知樣式") { nav.push(Screen.Notifications) }
                HairLine()
            }
            SettingsItem(Icons.Outlined.Contrast, "外觀", "淺色 / 深色") { nav.push(Screen.Appearance) }
            HairLine()
            SettingsItem(Icons.Outlined.Info, "關於", "版本 ${BuildConfig.VERSION_NAME}") { nav.push(Screen.About) }
        }
    }
}

@Composable
fun PermRow(title: String, sub: String, onOpen: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(3.dp))
            Text(sub, color = P.sub, fontSize = 13.sp)
        }
        Box(Modifier.height(44.dp).clip(RoundedCornerShape(50)).background(P.ink).clickNoRipple(onOpen).padding(horizontal = 22.dp), contentAlignment = Alignment.Center) {
            Text("開啟", color = P.onInk, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
fun SettingsItem(icon: ImageVector, title: String, sub: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clickNoRipple(onClick).padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, tint = P.ink, modifier = Modifier.size(26.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(2.dp))
            Text(sub, color = P.sub, fontSize = 13.sp)
        }
        Chevron()
    }
}

@Composable
fun AccountScreen(store: Store, nav: Nav) {
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("帳號", { nav.pop() })
        Column(Modifier.padding(horizontal = 22.dp)) {
            listOf("B站", "YouTube").forEachIndexed { i, name ->
                val logged = store.accounts[name] == true
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(name, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                        Spacer(Modifier.height(3.dp))
                        Text(if (logged) "已登入（只在本機標記）" else "未登入", color = P.sub, fontSize = 13.sp)
                    }
                    SmallPill(if (logged) "登出" else "登入", { store.accounts[name] = !logged; store.touch() })
                }
                HairLine()
            }
            Spacer(Modifier.height(14.dp))
            Text("0.1.0 未連接 B站 或 YouTube 帳號，這裡只記錄你揀過登入。", color = P.faint, fontSize = 13.sp)
        }
    }
}

@Composable
fun SyncScreen(store: Store, nav: Nav) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var msg by remember { mutableStateOf<String?>(null) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            runCatching { ctx.contentResolver.openOutputStream(uri)?.use { it.write(store.toJson().toString(2).toByteArray()) } }
                .onSuccess { msg = "已匯出" }.onFailure { msg = "匯出失敗" }
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val text = ctx.contentResolver.openInputStream(uri)!!.bufferedReader().use { it.readText() }
                store.fromJson(JSONObject(text)); store.save(); store.reload()
            }.onSuccess { msg = "已還原" }.onFailure { msg = "還原失敗，檔案格式不對" }
        }
    }
    fun backupNow() {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    val dir = File(ctx.getExternalFilesDir(null), "backup").apply { mkdirs() }
                    File(dir, "mollymusic-backup.json").writeText(store.toJson().toString())
                }.isSuccess
            }
            if (ok) { store.lastBackupMs = System.currentTimeMillis(); store.touch(); msg = "已備份到本機" } else msg = "備份失敗"
        }
    }
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("同步和備份", { nav.pop() })
        Column(Modifier.padding(horizontal = 22.dp)) {
            ToggleRow("自動備份", null, store.autoBackup) { store.autoBackup = it; store.touch(); if (it) backupNow() }
            HairLine()
            val last = if (store.lastBackupMs == 0L) "還沒備份過" else "上次備份 " + java.text.SimpleDateFormat("M/d HH:mm", java.util.Locale.getDefault()).format(java.util.Date(store.lastBackupMs))
            SettingRow("立即備份", last, null) { backupNow() }
            HairLine()
            SettingRow("從備份還原", null, null) {
                val f = File(File(ctx.getExternalFilesDir(null), "backup"), "mollymusic-backup.json")
                if (f.exists()) runCatching { store.fromJson(JSONObject(f.readText())); store.save(); store.reload() }.onSuccess { msg = "已從本機備份還原" }.onFailure { msg = "還原失敗" }
                else importLauncher.launch(arrayOf("application/json", "text/*", "*/*"))
            }
            HairLine()
            SettingRow("匯出資料", "CSV / JSON", null) { exportLauncher.launch("mollymusic-export.json") }
            if (msg != null) { Spacer(Modifier.height(14.dp)); Text(msg!!, color = P.sub, fontSize = 14.sp) }
            Spacer(Modifier.height(14.dp))
            Text("備份只存在這部手機，未有雲端同步。", color = P.faint, fontSize = 13.sp)
        }
    }
}

@Composable
fun NotificationsScreen(store: Store, nav: Nav) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("通知", { nav.pop() })
        Column(Modifier.padding(horizontal = 22.dp)) {
            // Preview only when a real, enabled scene can actually post a 播放提示 notification.
            // Mirrors SceneMonitorService.trigger(): a slot must point to an existing playlist, and a
            // notification is posted when 播放提示 is on, when the playlist has no link, or when the
            // scene has a Bluetooth device and 「沒連耳機／藍牙時」 is 「只通知我」.
            val preview = store.scenes.firstNotNullOfOrNull { s ->
                if (!s.enabled) return@firstNotNullOfOrNull null
                val pls = s.slots.mapNotNull { store.playlist(it.playlistId) }
                if (pls.isEmpty()) return@firstNotNullOfOrNull null
                val posts = store.notifPrompt || pls.any { it.link.isBlank() } || (s.deviceNames().isNotEmpty() && s.noBt == "notify")
                if (posts) s to pls.first() else null
            }
            if (preview != null) {
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).border(1.2.dp, P.ink, RoundedCornerShape(16.dp)).padding(16.dp)) {
                    Text("MollyMusic · 預覽", color = P.sub, fontSize = 12.sp)
                    Spacer(Modifier.height(4.dp))
                    Text("到了${preview.first.name}", color = P.ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                    Text("點一下開始播「${preview.second.name}」", color = P.ink, fontSize = 14.sp)
                }
                Spacer(Modifier.height(8.dp))
            }
            ToggleRow("播放提示", null, store.notifPrompt) { store.notifPrompt = it; store.touch() }
            HairLine()
            ToggleRow("顯示歌單封面", null, store.notifCover) { store.notifCover = it; store.touch() }
            HairLine()
            Row(
                Modifier.fillMaxWidth().clickNoRipple {
                    val i = android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, ctx.packageName)
                    ctx.startActivity(i)
                }.padding(vertical = 16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("系統通知設定", color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.NorthEast, null, tint = P.ink, modifier = Modifier.size(20.dp))
            }
        }
    }
}

@Composable
fun AppearanceScreen(store: Store, nav: Nav) {
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("外觀", { nav.pop() })
        Column(Modifier.padding(horizontal = 22.dp)) {
            listOf("system" to "跟隨系統", "light" to "淺色", "dark" to "深色").forEach { (k, label) ->
                Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    SmallPill(if (store.appearance == k) "已選" else "選擇", { store.appearance = k; store.touch() })
                }
                HairLine()
            }
        }
    }
}

@Composable
fun AboutScreen(store: Store, nav: Nav) {
    val ctx = LocalContext.current
    var msg by remember { mutableStateOf<String?>(null) }
    var licenses by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    Column(Modifier.fillMaxSize().background(P.bg).statusBarsPadding()) {
        PageHeader("關於", { nav.pop() })
        Column(Modifier.padding(horizontal = 22.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("版本", color = P.ink, fontSize = 17.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(3.dp))
                    Text(BuildConfig.VERSION_NAME, color = P.sub, fontSize = 13.sp)
                }
                SmallPill("檢查更新", {
                    scope.launch {
                        msg = "檢查中…"
                        msg = withContext(Dispatchers.IO) {
                            try {
                                val c = java.net.URL("https://api.github.com/repos/pierropropeller/my-music-control/releases/latest").openConnection() as java.net.HttpURLConnection
                                c.connectTimeout = 8000; c.readTimeout = 8000
                                if (c.responseCode != 200) "未能檢查更新（GitHub 回應 ${c.responseCode}）"
                                else {
                                    val tag = JSONObject(c.inputStream.bufferedReader().use { it.readText() }).optString("tag_name")
                                    if (tag.removePrefix("v") == BuildConfig.VERSION_NAME) "已是最新版本" else "最新版本：$tag"
                                }
                            } catch (e: Exception) { "未能檢查更新，請檢查網絡" }
                        }
                    }
                })
            }
            if (msg != null) Text(msg!!, color = P.sub, fontSize = 13.sp)
            HairLine()
            SettingRow("開放原始碼授權", null, null) { licenses = true }
        }
    }
    if (licenses) {
        AlertDialog(onDismissRequest = { licenses = false }, containerColor = P.card,
            title = { Text("開放原始碼授權", color = P.ink) },
            text = { Text("Jetpack Compose、AndroidX（Apache License 2.0）", color = P.ink) },
            confirmButton = { TextButton(onClick = { licenses = false }) { Text("關閉", color = P.ink) } })
    }
}
