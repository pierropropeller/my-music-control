package io.molly.music.scene

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.molly.music.MainActivity
import io.molly.music.MollyApp
import io.molly.music.R
import io.molly.music.data.MutePlace
import io.molly.music.data.Scene
import io.molly.music.data.Slot
import io.molly.music.ui.openLink
import java.time.LocalDateTime

data class WifiNet(val ssid: String, val connected: Boolean)
data class BtDev(val name: String, val address: String, val connected: Boolean)

object DeviceInfo {
    fun wifiList(ctx: Context): List<WifiNet> {
        val out = LinkedHashMap<String, WifiNet>()
        try {
            val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            val cur = currentSsid(ctx)
            if (cur != null) out[cur] = WifiNet(cur, true)
            @Suppress("DEPRECATION")
            wm.scanResults?.forEach { r ->
                @Suppress("DEPRECATION")
                val s = r.SSID?.trim('"').orEmpty()
                if (s.isNotBlank() && !out.containsKey(s)) out[s] = WifiNet(s, false)
            }
        } catch (_: Exception) {}
        return out.values.toList()
    }

    fun currentSsid(ctx: Context): String? = try {
        val wm = ctx.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
        @Suppress("DEPRECATION")
        val s = wm.connectionInfo?.ssid?.trim('"')
        if (s.isNullOrBlank() || s == "<unknown ssid>" || s == "0x") null else s
    } catch (_: Exception) { null }

    private fun hasBtConnect(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ContextCompat.checkSelfPermission(ctx, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun adapter(ctx: Context): BluetoothAdapter? =
        (ctx.getSystemService(Context.BLUETOOTH_SERVICE) as BluetoothManager).adapter

    fun btList(ctx: Context): List<BtDev> = try {
        if (!hasBtConnect(ctx)) emptyList()
        else {
            val ad = adapter(ctx) ?: return emptyList()
            val connected = connectedAddresses(ctx)
            ad.bondedDevices?.mapNotNull { d ->
                d.name?.let { BtDev(it, d.address ?: "", connected.contains(d.address)) }
            } ?: emptyList()
        }
    } catch (_: Exception) { emptyList() }

    fun findBondedByName(ctx: Context, name: String): BluetoothDevice? = try {
        if (!hasBtConnect(ctx)) null
        else adapter(ctx)?.bondedDevices?.firstOrNull { it.name == name }
    } catch (_: Exception) { null }

    fun isDeviceConnected(ctx: Context, name: String): Boolean =
        btList(ctx).any { it.name == name && it.connected }

    /** Best-effort: check A2DP / HEADSET / GATT connected devices. */
    private fun connectedAddresses(ctx: Context): Set<String> {
        val out = HashSet<String>()
        val ad = adapter(ctx) ?: return out
        if (!hasBtConnect(ctx)) return out
        for (profile in listOf(BluetoothProfile.A2DP, BluetoothProfile.HEADSET)) {
            try {
                val devices = ad.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
                    override fun onServiceConnected(p: Int, proxy: BluetoothProfile) {
                        try { proxy.connectedDevices.forEach { out.add(it.address) } } catch (_: Exception) {}
                        try { ad.closeProfileProxy(p, proxy) } catch (_: Exception) {}
                    }
                    override fun onServiceDisconnected(p: Int) {}
                }, profile)
            } catch (_: Exception) {}
        }
        // Also use reflection getConnectionState on bonded devices when available
        try {
            ad.bondedDevices?.forEach { d ->
                try {
                    val m = d.javaClass.getMethod("isConnected")
                    if (m.invoke(d) as Boolean) out.add(d.address)
                } catch (_: Exception) {}
            }
        } catch (_: Exception) {}
        return out
    }

    /**
     * Connect a bonded Bluetooth device by name (same idea as Tasker's Bluetooth Connection).
     * Uses the hidden BluetoothDevice.connect() / A2DP connect when available.
     */
    fun connectByName(ctx: Context, name: String): Boolean {
        if (name.isBlank()) return false
        if (isDeviceConnected(ctx, name)) return true
        val device = findBondedByName(ctx, name) ?: return false
        return try {
            // Prefer createBond only if not bonded — here already bonded.
            var ok = false
            try {
                val m = device.javaClass.getMethod("connect")
                ok = (m.invoke(device) as? Boolean) == true
            } catch (_: Exception) {}
            val ad = adapter(ctx) ?: return ok
            ad.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    try {
                        val connect = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                        connect.invoke(proxy, device)
                    } catch (_: Exception) {}
                    try { ad.closeProfileProxy(profile, proxy) } catch (_: Exception) {}
                }
                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.A2DP)
            ad.getProfileProxy(ctx, object : BluetoothProfile.ServiceListener {
                override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                    try {
                        val connect = proxy.javaClass.getMethod("connect", BluetoothDevice::class.java)
                        connect.invoke(proxy, device)
                    } catch (_: Exception) {}
                    try { ad.closeProfileProxy(profile, proxy) } catch (_: Exception) {}
                }
                override fun onServiceDisconnected(profile: Int) {}
            }, BluetoothProfile.HEADSET)
            true
        } catch (_: Exception) { false }
    }
}

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SceneMonitorService.startIfNeeded(context)
    }
}

/** Wakes scene checks on Wi-Fi / Bluetooth changes without a foreground service. */
class SceneWakeReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        SceneMonitorService.startIfNeeded(context)
    }
}

/**
 * Watches Wi-Fi and Bluetooth. On scene arrival:
 * - if a Bluetooth device is set and not connected, connect it
 * - then open the playlist by ACTION_VIEW deeplink, or post a tap-to-open notification
 *   depending on 「沒連耳機／藍牙時」
 */
class SceneMonitorService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private val insideWifi = HashMap<String, Boolean>()
    private val insideBt = HashMap<String, Boolean>()
    private val leftAt = HashMap<String, Long>()
    private val firedSlot = HashMap<String, String>()
    private var savedMusic = -1
    private var savedNotif = -1
    private var savedRinger = -1
    private var muteRestoreAt = 0L
    private var muteActiveKey: String? = null
    /** True while a mute rule has lowered the volume, so scene volume does not fight it. */
    private var muteInEffect = false
        set(value) { field = value; mediaMuteActive = value }

    private val tick = object : Runnable {
        override fun run() {
            val store = MollyApp.instance.store
            if (!store.scenes.any { it.enabled } && !store.muteWatching()) {
                runCatching { restoreMute() }
                syncMonitoring()
                stopSelf()
                return
            }
            runCatching { checkMute() }
            runCatching { checkScenes() }
            handler.postDelayed(this, 15_000)
        }
    }

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == BluetoothDevice.ACTION_ACL_CONNECTED ||
                intent?.action == BluetoothDevice.ACTION_ACL_DISCONNECTED ||
                intent?.action == WifiManager.NETWORK_STATE_CHANGED_ACTION
            ) {
                handler.post { runCatching { checkScenes() } }
            }
        }
    }

    private val audioCallback = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
            runCatching { checkMute() }
        }
        override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
            runCatching { checkMute() }
        }
    }

    private val dndReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (MollyApp.instance.store.muteWatching()) runCatching { checkMute() }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private var registered = false
    private var monitoring = false

    override fun onCreate() {
        super.onCreate()
        createChannels()
        // Never a foreground service: Android would force an ongoing 「正在留意場景」 notification.
        // Clear one left over from 0.1.0.
        runCatching { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(1) }
        syncMonitoring()
    }

    /** Register receivers and the periodic check only while a scene or mute needs watching. */
    private fun syncMonitoring() {
        val store = MollyApp.instance.store
        val needed = store.scenes.any { it.enabled } || store.muteWatching()
        if (needed && !monitoring) {
            monitoring = true
            val f = IntentFilter().apply {
                addAction(BluetoothDevice.ACTION_ACL_CONNECTED)
                addAction(BluetoothDevice.ACTION_ACL_DISCONNECTED)
                addAction(WifiManager.NETWORK_STATE_CHANGED_ACTION)
            }
            try {
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(btReceiver, f, RECEIVER_NOT_EXPORTED)
                else registerReceiver(btReceiver, f)
                registered = true
            } catch (_: Exception) {}
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.registerAudioDeviceCallback(audioCallback, handler)
            val dndFilter = IntentFilter(NotificationManager.ACTION_INTERRUPTION_FILTER_CHANGED)
            try {
                if (Build.VERSION.SDK_INT >= 33) registerReceiver(dndReceiver, dndFilter, RECEIVER_NOT_EXPORTED)
                else registerReceiver(dndReceiver, dndFilter)
                dndReceiverRegistered = true
            } catch (e: Exception) {
                android.util.Log.w("SceneMonitorService", "Cannot listen for DND changes", e)
            }
            handler.post(tick)
        } else if (!needed) {
            handler.removeCallbacks(tick)
            if (monitoring) {
                val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
                am.unregisterAudioDeviceCallback(audioCallback)
                monitoring = false
            }
            if (registered) {
                try { unregisterReceiver(btReceiver) } catch (_: Exception) {}
                registered = false
            }
            if (dndReceiverRegistered) {
                try { unregisterReceiver(dndReceiver) } catch (_: Exception) {}
                dndReceiverRegistered = false
            }
        }
    }

    private var dndReceiverRegistered = false

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_PLAY) {
            openLink(this, intent.getStringExtra("link").orEmpty())
        }
        syncMonitoring()
        val store = MollyApp.instance.store
        runCatching { if (store.muteWatching()) checkMute() else restoreMute() }
        val needed = store.scenes.any { it.enabled } || store.muteWatching()
        return if (needed) START_STICKY else START_NOT_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        if (!MollyApp.instance.store.muteWatching()) runCatching { restoreMute() }
        if (registered) try { unregisterReceiver(btReceiver) } catch (_: Exception) {}
        if (dndReceiverRegistered) try { unregisterReceiver(dndReceiver) } catch (_: Exception) {}
        if (monitoring) (getSystemService(Context.AUDIO_SERVICE) as AudioManager).unregisterAudioDeviceCallback(audioCallback)
        monitoring = false
        super.onDestroy()
    }

    private fun checkScenes() {
        val store = MollyApp.instance.store
        val ssid = DeviceInfo.currentSsid(this)
        val now = LocalDateTime.now()
        for (s in store.scenes) {
            if (!s.enabled) continue
            val names = s.deviceNames()
            val wifiHit = s.wifi.isNotEmpty() && ssid != null && s.wifi.contains(ssid)
            val btHit = names.any { SceneRunner.isConnected(this, it) }
            val wifiOk = s.wifi.isEmpty() || wifiHit
            val deviceOk = names.isEmpty() || btHit
            val here = (s.wifi.isNotEmpty() || names.isNotEmpty()) && wifiOk && deviceOk
            val was = insideWifi[s.id] ?: false
            val slot = slotNow(s, now)
            val slotKey = slot?.let { s.slots.indexOf(it).toString() + ":" + it.startMin + ":" + it.endMin + ":" + it.allDay + ":" + now.toLocalDate() }
            if (here && !was) {
                val left = leftAt[s.id]
                val awayLongEnough = left == null || System.currentTimeMillis() - left >= 3 * 60_000L
                if (awayLongEnough) {
                    trigger(s, now)
                    firedSlot[s.id] = slotKey ?: ""
                }
            } else if (here && was && slotKey != null && firedSlot[s.id] != null && firedSlot[s.id] != slotKey) {
                // Already at home: when a new time slot starts, play that slot even if nothing just connected.
                trigger(s, now)
                firedSlot[s.id] = slotKey
            }
            if (!here) {
                if (was) leftAt[s.id] = System.currentTimeMillis()
                firedSlot.remove(s.id)
            }
            if (here && firedSlot[s.id] == null && slotKey != null) firedSlot[s.id] = slotKey
            insideWifi[s.id] = here
        }
    }

    internal fun slotNow(s: Scene, now: LocalDateTime): Slot? {
        val day = now.dayOfWeek.value
        val min = now.hour * 60 + now.minute
        return s.slots.firstOrNull { sl ->
            if (sl.allDay) sl.days.contains(day)
            else if (sl.startMin < 0 || sl.endMin < 0) false
            else if (sl.endMin > sl.startMin) sl.days.contains(day) && min >= sl.startMin && min < sl.endMin
            else (sl.days.contains(day) && min >= sl.startMin) ||
                (sl.days.contains(if (day == 1) 7 else day - 1) && min < sl.endMin)
        }
    }

    private fun trigger(s: Scene, now: LocalDateTime) {
        val store = MollyApp.instance.store
        val slot = slotNow(s, now) ?: return
        val pl = store.playlist(slot.playlistId) ?: return
        store.lastSceneId = s.id
        store.lastSceneAtMs = System.currentTimeMillis()
        store.touch()
        applySceneVolume(s)
        // Connect Bluetooth device first if needed
        val names = s.deviceNames()
        val already = names.firstOrNull { SceneRunner.isConnected(this, it) }
        if (already == null && names.size == 1 && names[0] != io.molly.music.data.WIRED_HEADPHONES) {
            DeviceInfo.connectByName(this, names[0])
        }
        val btConnected = names.isEmpty() || names.any { SceneRunner.isConnected(this, it) }
        // 「沒連耳機／藍牙時」
        if (!btConnected) {
            when (s.noBt) {
                "none" -> return
                "notify" -> { postPrompt(s, pl.name, pl.link); return }
                "speaker" -> { /* fall through: still open playlist link */ }
            }
        }
        if (!store.notifPrompt && pl.link.isNotBlank()) {
            openLink(this, pl.link)
        } else if (s.noBt == "notify" && !btConnected) {
            postPrompt(s, pl.name, pl.link)
        } else if (pl.link.isNotBlank()) {
            // Prefer notifying so user can tap; if prompt off, open immediately
            if (store.notifPrompt) postPrompt(s, pl.name, pl.link)
            else openLink(this, pl.link)
        } else {
            postPrompt(s, pl.name, "")
        }
    }

    /** 「自動設媒體音量」: set this scene's media volume, unless a mute rule is in effect. */
    private fun applySceneVolume(s: Scene) {
        if (!s.autoVolume) return
        if (muteInEffect) return
        try {
            val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = Math.round(max * s.volumePct.coerceIn(0, 100) / 100f)
            am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (e: Exception) {
            android.util.Log.w("SceneMonitorService", "Cannot set scene volume", e)
        }
    }

    private fun postPrompt(s: Scene, playlistName: String, link: String) {
        val store = MollyApp.instance.store
        val open = Intent(this, MainActivity::class.java)
        val pi = if (link.isNotBlank()) {
            val i = Intent(this, SceneMonitorService::class.java).setAction(ACTION_PLAY).putExtra("link", link)
            PendingIntent.getService(this, s.id.hashCode(), i, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } else PendingIntent.getActivity(this, s.id.hashCode(), open, PendingIntent.FLAG_IMMUTABLE)
        val b = NotificationCompat.Builder(this, CH_PROMPT)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("到了${s.name}")
            .setContentText("點一下開始播「$playlistName」")
            .setContentIntent(pi)
            .setAutoCancel(true)
        if (store.notifCover) {
            store.playlist(s.slots.firstOrNull()?.playlistId)?.coverPath?.let { path ->
                runCatching { android.graphics.BitmapFactory.decodeFile(path) }.getOrNull()?.let { b.setLargeIcon(it) }
            }
        }
        try { (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).notify(s.id.hashCode(), b.build()) } catch (_: Exception) {}
    }

    private val dndState by lazy { getSharedPreferences("molly_dnd_state", Context.MODE_PRIVATE) }
    private var lastDndAccess: Boolean? = null

    private fun headphonesConnected(): Boolean {
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        return am.getDevices(AudioManager.GET_DEVICES_OUTPUTS).any { d ->
            d.isSink && when (d.type) {
                AudioDeviceInfo.TYPE_WIRED_HEADSET,
                AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
                AudioDeviceInfo.TYPE_USB_HEADSET,
                AudioDeviceInfo.TYPE_USB_DEVICE,
                AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
                AudioDeviceInfo.TYPE_BLUETOOTH_SCO,
                AudioDeviceInfo.TYPE_HEARING_AID,
                AudioDeviceInfo.TYPE_BLE_HEADSET -> true
                else -> false
            }
        }
    }

    private fun warnDndAccess(message: String = DND_ACCESS_MESSAGE) {
        android.util.Log.w("SceneMonitorService", message)
        android.widget.Toast.makeText(applicationContext, message, android.widget.Toast.LENGTH_LONG).show()
    }

    private fun setDnd(filter: Int): Boolean {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.isNotificationPolicyAccessGranted) {
            if (lastDndAccess != false) warnDndAccess()
            lastDndAccess = false
            return false
        }
        return try {
            val current = nm.currentInterruptionFilter
            if (current != filter) {
                if (!dndState.contains("original")) {
                    dndState.edit().putInt("original", current).apply()
                }
                nm.setInterruptionFilter(filter)
                dndState.edit().putInt("lastSet", filter).apply()
            }
            true
        } catch (e: Exception) {
            android.util.Log.w("SceneMonitorService", "Cannot change DND", e)
            warnDndAccess("MollyMusic 無法更改請勿打擾，請檢查請勿打擾權限。")
            false
        }
    }

    private fun checkMute() {
        val store = MollyApp.instance.store
        if (!store.muteWatching()) { restoreMute(); return }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val access = nm.isNotificationPolicyAccessGranted
        val headphones = headphonesConnected()
        val ssid = DeviceInfo.currentSsid(this)
        val place: MutePlace? = store.mutePlaces.firstOrNull { it.enabled && ssid != null && it.networks().contains(ssid) }
        if (place == null && !store.muteEnabled) {
            // Not at an enabled place, and the all-day rule is switched off.
            restoreMute()
            return
        }
        val mode = place?.mode ?: store.muteAlwaysMode
        if (mode == "none") {
            restoreMute()
            return
        }
        val keepRinger = if (place != null) false else store.muteKeepRinger
        val key = (place?.id ?: "always") + ":" + mode + ":" + headphones
        val changedPermission = lastDndAccess != access
        if (!access && lastDndAccess != false && (mode == "dnd" || headphones || nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE)) {
            warnDndAccess()
            lastDndAccess = false
        } else if (access) {
            lastDndAccess = true
        }

        if (headphones) {
            if (muteActiveKey != key) {
                restoreVolumes()
                muteActiveKey = key
            }
            if (nm.currentInterruptionFilter == NotificationManager.INTERRUPTION_FILTER_NONE) {
                if (setDnd(NotificationManager.INTERRUPTION_FILTER_PRIORITY)) {
                    dndState.edit().putBoolean("lifted", true).apply()
                }
            } else if (mode == "dnd" && dndState.getBoolean("modeDnd", false)) {
                // A previous speaker DND state must still be restored after disconnecting.
                dndState.edit().putBoolean("lifted", true).apply()
            }
            dndState.edit().putBoolean("headphones", true).apply()
            return
        }

        val disconnected = dndState.getBoolean("headphones", false)
        val newlyGranted = changedPermission && access
        if (muteActiveKey != key) {
            // Switching from one muted context to another should retain saved volumes,
            // but release a ringer state left by the previous context.
            applyMute(mode, keepRinger)
            muteActiveKey = key
            val mins = place?.restoreMin ?: store.muteRestoreMin
            muteRestoreAt = System.currentTimeMillis() + mins * 60_000L
            applySpeakerDnd(mode)
        } else {
            if (disconnected || (newlyGranted && mode == "dnd")) applySpeakerDnd(mode)
            if (muteRestoreAt > 0 && System.currentTimeMillis() >= muteRestoreAt) {
                // 「手動調節後還原」 — after the window, keep mute while still in zone;
                // only used as a hint for how long to re-apply if user changed volume.
                muteRestoreAt = 0L
            }
        }
        dndState.edit().putBoolean("headphones", false).apply()
    }

    private fun applySpeakerDnd(mode: String) {
        if (mode == "dnd") {
            if (setDnd(NotificationManager.INTERRUPTION_FILTER_NONE)) {
                dndState.edit().putBoolean("modeDnd", true).remove("lifted").apply()
            }
        } else if (dndState.getBoolean("lifted", false) && !dndState.getBoolean("modeDnd", false)) {
            // Restore a system DND setting that this app relaxed for headphones.
            if (setDnd(NotificationManager.INTERRUPTION_FILTER_NONE)) {
                dndState.edit().remove("lifted").apply()
            }
        } else if (dndState.getBoolean("modeDnd", false)) {
            restoreDnd()
        }
    }

    private fun restoreDnd() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!dndState.contains("original")) {
            dndState.edit().remove("lifted").remove("modeDnd").remove("headphones").remove("lastSet").apply()
            return
        }
        if (!nm.isNotificationPolicyAccessGranted) {
            warnDndAccess("MollyMusic 無法還原請勿打擾，請開啟請勿打擾權限。")
            return
        }
        try {
            val original = dndState.getInt("original", NotificationManager.INTERRUPTION_FILTER_ALL)
            if (original != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) {
                nm.setInterruptionFilter(original)
            }
            dndState.edit().clear().apply()
        } catch (e: Exception) {
            android.util.Log.w("SceneMonitorService", "Cannot restore DND", e)
            warnDndAccess("MollyMusic 無法還原請勿打擾，請檢查請勿打擾權限。")
        }
    }

    private fun applyMute(mode: String, keepRinger: Boolean) {
        muteInEffect = true
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (savedMusic < 0) savedMusic = am.getStreamVolume(AudioManager.STREAM_MUSIC)
            if (savedNotif < 0) savedNotif = am.getStreamVolume(AudioManager.STREAM_NOTIFICATION)
            if (savedRinger < 0) savedRinger = am.ringerMode
            if (mode != "ringer") am.setStreamVolume(AudioManager.STREAM_MUSIC, 0, 0)
            if (mode == "ringer") {
                am.ringerMode = AudioManager.RINGER_MODE_SILENT
                am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
            } else if (mode == "dnd") {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                // Remember the system DND state before changing ringer mode, which can also affect it.
                if (!dndState.contains("original")) {
                    dndState.edit().putInt("original", nm.currentInterruptionFilter).apply()
                }
                am.ringerMode = AudioManager.RINGER_MODE_SILENT
                am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
            } else if (!keepRinger) {
                am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, 0, 0)
            }
        } catch (e: Exception) {
            android.util.Log.w("SceneMonitorService", "Cannot fully apply mute", e)
        }
    }

    private fun restoreVolumes() {
        muteInEffect = false
        if (savedMusic < 0 && savedRinger < 0) return
        val am = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val dndBefore = nm.currentInterruptionFilter
        // Relax DND before restoring the ringer, otherwise Android may reject the change.
        if (dndBefore == NotificationManager.INTERRUPTION_FILTER_NONE &&
            MollyApp.instance.store.muteWatching() && headphonesConnected() && nm.isNotificationPolicyAccessGranted) {
            if (setDnd(NotificationManager.INTERRUPTION_FILTER_PRIORITY)) {
                dndState.edit().putBoolean("lifted", true).apply()
            }
        }
        try {
            if (savedMusic >= 0) am.setStreamVolume(AudioManager.STREAM_MUSIC, savedMusic, 0)
            if (savedNotif >= 0) am.setStreamVolume(AudioManager.STREAM_NOTIFICATION, savedNotif, 0)
            if (savedRinger >= 0 && am.ringerMode != savedRinger) am.ringerMode = savedRinger
        } catch (e: Exception) {
            android.util.Log.w("SceneMonitorService", "Cannot fully restore audio", e)
        }
        savedMusic = -1; savedNotif = -1; savedRinger = -1
    }

    private fun restoreMute() {
        restoreDnd()
        restoreVolumes()
        muteActiveKey = null
    }

    private fun createChannels() {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.createNotificationChannel(NotificationChannel(CH_MONITOR, "場景監察", NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CH_PROMPT, "播放提示", NotificationManager.IMPORTANCE_DEFAULT))
    }

    companion object {
        const val CH_MONITOR = "monitor"
        /** True while a mute rule has lowered the media volume. Read by the volume preview. */
        @Volatile
        var mediaMuteActive = false
            private set

        const val CH_PROMPT = "prompt"
        const val ACTION_PLAY = "io.molly.music.PLAY"
        const val DND_ACCESS_MESSAGE = "未開啟請勿打擾權限，MollyMusic 無法更改請勿打擾。請到「場景」開啟權限。" 

        /** Starts the plain background service only when something needs watching; otherwise stops it. */
        fun slotAt(s: Scene, now: LocalDateTime): Slot? {
            val day = now.dayOfWeek.value
            val min = now.hour * 60 + now.minute
            return s.slots.firstOrNull { sl ->
                if (sl.allDay) sl.days.contains(day)
                else if (sl.startMin < 0 || sl.endMin < 0) false
                else if (sl.endMin > sl.startMin) sl.days.contains(day) && min >= sl.startMin && min < sl.endMin
                else (sl.days.contains(day) && min >= sl.startMin) ||
                    (sl.days.contains(if (day == 1) 7 else day - 1) && min < sl.endMin)
            }
        }

        fun startIfNeeded(ctx: Context) {
            val store = (ctx.applicationContext as MollyApp).store
            val needed = store.scenes.any { it.enabled } || store.muteWatching()
            val i = Intent(ctx, SceneMonitorService::class.java)
            if (!store.muteWatching()) {
                // Restore DND even if Android previously killed the monitoring service.
                val prefs = ctx.getSharedPreferences("molly_dnd_state", Context.MODE_PRIVATE)
                if (prefs.contains("original")) {
                    val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                    try {
                        if (!nm.isNotificationPolicyAccessGranted) throw SecurityException("DND access not granted")
                        val original = prefs.getInt("original", NotificationManager.INTERRUPTION_FILTER_ALL)
                        if (original != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) nm.setInterruptionFilter(original)
                        prefs.edit().clear().apply()
                    } catch (e: Exception) {
                        android.util.Log.w("SceneMonitorService", "Cannot restore DND", e)
                        android.widget.Toast.makeText(ctx.applicationContext,
                            "MollyMusic 無法還原請勿打擾，請檢查請勿打擾權限。",
                            android.widget.Toast.LENGTH_LONG).show()
                    }
                }
            }
            try {
                if (needed) ctx.startService(i) else ctx.stopService(i)
            } catch (_: Exception) {}
            runCatching { (ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).cancel(1) }
        }
    }
}
