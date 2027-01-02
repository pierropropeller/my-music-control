package io.molly.music.scene

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.molly.music.MollyApp
import io.molly.music.data.Scene
import java.time.LocalDateTime

/** Progress shown after the scene list 執行 button. */
object SceneRunState {
    var sceneId by mutableStateOf<String?>(null)
    var runToken by mutableIntStateOf(0)
    var phase by mutableStateOf("") // connecting | failed | opened | opening
    var device by mutableStateOf("")
    var playlist by mutableStateOf("")
}

object SceneRunner {
    fun devicesOf(s: Scene) = s.deviceNames()

    fun isConnected(ctx: Context, name: String): Boolean {
        if (name == io.molly.music.data.WIRED_HEADPHONES) return wired(ctx)
        return DeviceInfo.isDeviceConnected(ctx, name)
    }

    fun wired(ctx: Context): Boolean {
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as android.media.AudioManager
        return am.getDevices(android.media.AudioManager.GET_DEVICES_OUTPUTS).any { d ->
            d.isSink && (d.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADSET ||
                d.type == android.media.AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                d.type == android.media.AudioDeviceInfo.TYPE_USB_HEADSET)
        }
    }

    fun anyConnected(ctx: Context, s: Scene): String? = devicesOf(s).firstOrNull { isConnected(ctx, it) }

    fun execute(ctx: Context, s: Scene) {
        val store = MollyApp.instance.store
        val now = LocalDateTime.now()
        val slot = SceneMonitorService.slotAt(s, now) ?: s.slots.firstOrNull()
        val pl = store.playlist(slot?.playlistId)
        val names = devicesOf(s)
        val already = anyConnected(ctx, s)
        SceneRunState.sceneId = s.id
        SceneRunState.runToken++
        SceneRunState.playlist = pl?.name ?: ""
        if (names.isEmpty() || already != null) {
            SceneRunState.device = already ?: ""
            SceneRunState.phase = "opened"
            if (pl != null && pl.link.isNotBlank()) io.molly.music.ui.openLink(ctx, pl.link)
            return
        }
        // None connected. If several are selected and none is connected, do not pick a priority.
        if (names.size > 1) {
            SceneRunState.device = names.joinToString("、")
            SceneRunState.phase = "failed"
            return
        }
        val one = names.first()
        SceneRunState.device = one
        if (one == io.molly.music.data.WIRED_HEADPHONES) {
            SceneRunState.phase = "failed"
            return
        }
        SceneRunState.phase = "connecting"
        DeviceInfo.connectByName(ctx, one)
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            if (isConnected(ctx, one)) {
                SceneRunState.phase = "opened"
                if (pl != null && pl.link.isNotBlank()) io.molly.music.ui.openLink(ctx, pl.link)
            } else {
                SceneRunState.phase = "failed"
            }
        }, 4000)
    }
}
