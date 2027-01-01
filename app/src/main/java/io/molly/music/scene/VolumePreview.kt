package io.molly.music.scene

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager

/**
 * Lets her hear the 「自動設媒體音量」 level while dragging the slider on the edit scene screen.
 * The media volume from before the first drag is remembered (also on disk, so a killed app can
 * still put it back) and restored when she leaves the screen.
 */
object VolumePreview {
    private const val PREFS = "molly_volume_preview"
    private const val KEY = "saved"
    private var saved = -1

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** DND (No interruptions / alarms only) or a MollyMusic mute that lowered the media volume. */
    fun blocked(ctx: Context): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val f = nm.currentInterruptionFilter
        if (f == NotificationManager.INTERRUPTION_FILTER_NONE || f == NotificationManager.INTERRUPTION_FILTER_ALARMS) return true
        return SceneMonitorService.mediaMuteActive
    }

    fun preview(ctx: Context, pct: Int) {
        if (blocked(ctx)) return
        val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        try {
            if (saved < 0) {
                saved = am.getStreamVolume(AudioManager.STREAM_MUSIC)
                prefs(ctx).edit().putInt(KEY, saved).commit()
            }
            val max = am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)
            val target = Math.round(max * pct.coerceIn(0, 100) / 100f).coerceIn(0, max)
            if (am.getStreamVolume(AudioManager.STREAM_MUSIC) != target) am.setStreamVolume(AudioManager.STREAM_MUSIC, target, 0)
        } catch (e: Exception) {
            android.util.Log.w("VolumePreview", "Cannot preview volume", e)
        }
    }

    /** Put back the volume from before the preview. Does nothing if no preview happened. */
    fun restore(ctx: Context) {
        val p = prefs(ctx)
        val v = if (saved >= 0) saved else p.getInt(KEY, -1)
        saved = -1
        if (v < 0) { if (p.contains(KEY)) p.edit().remove(KEY).apply(); return }
        p.edit().remove(KEY).apply()
        // While muted, the mute owns the volume (and restores its own saved value later).
        if (SceneMonitorService.mediaMuteActive) return
        try {
            val am = ctx.getSystemService(Context.AUDIO_SERVICE) as AudioManager
            am.setStreamVolume(AudioManager.STREAM_MUSIC, v.coerceIn(0, am.getStreamMaxVolume(AudioManager.STREAM_MUSIC)), 0)
        } catch (e: Exception) {
            android.util.Log.w("VolumePreview", "Cannot restore volume", e)
        }
    }
}
