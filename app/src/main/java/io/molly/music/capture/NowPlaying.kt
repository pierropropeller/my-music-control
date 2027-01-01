package io.molly.music.capture

import android.os.SystemClock
import android.media.session.MediaController
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * What another music app is playing right now, read from its media session by [MediaListenerService].
 * Only observed, never controlled: MollyMusic does not pause or skip other apps.
 */
object NowPlaying {
    var active by mutableStateOf(false)
        private set
    var playId by mutableLongStateOf(0L)
        private set
    var pkg by mutableStateOf("")
        private set
    var appLabel by mutableStateOf("")
        private set
    var title by mutableStateOf("")
        private set
    var artist by mutableStateOf("")
        private set
    var playing by mutableStateOf(false)
        private set
    /** Position in ms at [positionAtElapsed]. */
    var positionMs by mutableLongStateOf(0L)
        private set
    var positionAtElapsed by mutableLongStateOf(0L)
        private set
    var speed by mutableStateOf(1f)
        private set
    /** Track length in ms, 0 when the player does not report it. */
    var durationMs by mutableLongStateOf(0L)
        private set

    /** Controller of the app that is playing, so pause / previous / next can be sent. */
    var controller: MediaController? = null

    fun update(
        playId: Long, pkg: String, appLabel: String, title: String, artist: String,
        playing: Boolean, positionMs: Long, speed: Float, durationMs: Long,
    ) {
        this.playId = playId
        this.pkg = pkg
        this.appLabel = appLabel
        this.title = title
        this.artist = artist
        this.playing = playing
        this.positionMs = positionMs.coerceAtLeast(0)
        this.positionAtElapsed = SystemClock.elapsedRealtime()
        this.speed = if (speed > 0f) speed else 1f
        this.durationMs = durationMs.coerceAtLeast(0)
        active = true
    }

    fun clear(pkg: String) {
        if (this.pkg == pkg || pkg.isEmpty()) active = false
    }

    /** Estimated position now. */
    fun positionNow(): Long {
        if (!active) return 0
        val p = if (playing) positionMs + ((SystemClock.elapsedRealtime() - positionAtElapsed) * speed).toLong() else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }
}
