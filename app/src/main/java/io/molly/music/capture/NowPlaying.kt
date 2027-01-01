package io.molly.music.capture

import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.PlaybackState
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** The latest media session, including a paused session cached while MollyMusic is open. */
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

    /** Controller of the current player, used for resume / previous / next and fresh position polls. */
    var controller: MediaController? = null

    private var clearPausedOnResume = false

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
        active = title.isNotBlank()
    }

    /**
     * Poll the actual PlaybackState instead of waiting for another notification. Some players do
     * not repost after unlock, which previously left Compose stuck at a stale 100% position.
     */
    fun refreshFromController() {
        val c = controller ?: return
        if (title.isBlank()) return
        runCatching {
            val state = c.playbackState ?: return@runCatching
            val isPlaying = state.state == PlaybackState.STATE_PLAYING
            var freshPosition = state.position.coerceAtLeast(0)
            if (isPlaying && state.lastPositionUpdateTime > 0L) {
                val elapsed = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
                if (elapsed >= 0L) {
                    val playbackSpeed = if (state.playbackSpeed > 0f) state.playbackSpeed else 1f
                    freshPosition += (elapsed * playbackSpeed).toLong()
                }
            }
            val freshDuration = c.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)
                ?.takeIf { it > 0L } ?: durationMs
            update(playId, pkg, appLabel, title, artist, isPlaying, freshPosition,
                if (state.playbackSpeed > 0f) state.playbackSpeed else 1f, freshDuration)
        }
    }

    /** Keep a paused / dismissed notification available with a resume button until relaunch. */
    fun pause(pkg: String) {
        if (this.pkg != pkg && pkg.isNotEmpty()) return
        if (!active) return
        val frozen = positionNow()
        positionMs = frozen
        positionAtElapsed = SystemClock.elapsedRealtime()
        playing = false
    }

    fun clear(pkg: String) {
        if (this.pkg == pkg || pkg.isEmpty()) {
            active = false
            playing = false
        }
    }

    fun onAppBackground() {
        clearPausedOnResume = active && !playing
    }

    fun onAppForeground() {
        if (clearPausedOnResume && active && !playing) clear("")
        clearPausedOnResume = false
    }

    /** Estimated position now. Paused positions never advance. */
    fun positionNow(): Long {
        if (!active) return 0
        val p = if (playing) positionMs + ((SystemClock.elapsedRealtime() - positionAtElapsed) * speed).toLong() else positionMs
        return if (durationMs > 0) p.coerceIn(0, durationMs) else p.coerceAtLeast(0)
    }
}
