package io.molly.music.capture

import android.graphics.Bitmap
import java.io.File
import android.app.Notification
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import io.molly.music.MollyApp
import io.molly.music.data.AppIcons
import io.molly.music.data.Play
import io.molly.music.genre.NeteaseGenre
import io.molly.music.genre.YoutubeGenre
import java.util.concurrent.Executors

/**
 * Records listening history from media notifications of other apps.
 * Needs the user to grant 通知使用權 (notification listener access).
 * Genre is filled asynchronously from NetEase 音乐百科 when possible.
 */
class MediaListenerService : NotificationListenerService() {
    private class Active(
        val id: Long,
        var title: String,
        var artist: String,
        var listenedMs: Long,
        var lastTick: Long,
        var playing: Boolean,
        /** When the media notification disappeared; 0 while it is showing. */
        var removedAt: Long = 0,
    )

    private val active = HashMap<String, Active>()
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            var anyPlaying = false
            synchronized(active) {
                val now = System.currentTimeMillis()
                for (a in active.values) {
                    if (a.playing && a.removedAt == 0L) {
                        a.listenedMs += now - a.lastTick
                        a.lastTick = now
                        anyPlaying = true
                        MollyApp.instance.store.updatePlayDuration(a.id, (a.listenedMs / 1000).toInt())
                    }
                }
            }
            if (anyPlaying) ticker.postDelayed(this, 5_000)
        }
    }

    private fun restartTicker() {
        ticker.removeCallbacks(tick)
        ticker.postDelayed(tick, 5_000)
    }

    private fun Active.advance(now: Long) {
        if (playing && removedAt == 0L) listenedMs += now - lastTick
        lastTick = now
    }

    override fun onListenerConnected() {
        super.onListenerConnected()
        // This system-bound service keeps the process alive, so scene checks can run without a foreground notification.
        io.molly.music.scene.SceneMonitorService.startIfNeeded(this)
        // Pick up media that was already playing before the listener connected.
        runCatching { activeNotifications?.forEach { onNotificationPosted(it) } }
    }

    override fun onDestroy() {
        ticker.removeCallbacks(tick)
        MollyApp.instance.store.flush()
        super.onDestroy()
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val n = sbn.notification ?: return
        val isMedia = n.category == Notification.CATEGORY_TRANSPORT || n.extras.containsKey(Notification.EXTRA_MEDIA_SESSION)
        if (!isMedia) return
        // Tasker %antitle1 / %antext1: first title and first text. Some posts put arrays.
        val notifTitle = firstExtra(n.extras, Notification.EXTRA_TITLE)
        val notifText = firstExtra(n.extras, Notification.EXTRA_TEXT)
        var sessionTitle: String? = null
        var sessionArtist: String? = null
        var mediaId: String? = null
        var durationMs = 0L
        var positionMs = -1L
        var speed = 1f
        var sessionPlaying: Boolean? = null
        try {
            val token = n.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
            if (token != null) {
                NowPlaying.controller = MediaController(this, token)
                val md = MediaController(this, token).metadata
                if (md != null) {
                    sessionTitle = md.getString(MediaMetadata.METADATA_KEY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)?.trim()?.takeIf { it.isNotEmpty() }
                    sessionArtist = md.getString(MediaMetadata.METADATA_KEY_ARTIST)?.trim()?.takeIf { it.isNotEmpty() }
                        ?: md.getString(MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE)?.trim()?.takeIf { it.isNotEmpty() }
                    durationMs = md.getLong(MediaMetadata.METADATA_KEY_DURATION)
                    val ps = MediaController(this, token).playbackState
                    if (ps != null) {
                        positionMs = ps.position
                        speed = ps.playbackSpeed
                        if (ps.state == PlaybackState.STATE_PLAYING && ps.lastPositionUpdateTime > 0) {
                            val dt = SystemClock.elapsedRealtime() - ps.lastPositionUpdateTime
                            if (dt in 0..3_600_000) positionMs += (dt * (if (ps.playbackSpeed > 0f) ps.playbackSpeed else 1f)).toLong()
                        }
                        sessionPlaying = ps.state == PlaybackState.STATE_PLAYING
                    }
                    md.getString(MediaMetadata.METADATA_KEY_MEDIA_ID)?.trim()?.takeIf { it.isNotEmpty() }?.let { mediaId = it }
                }
            }
        } catch (_: Exception) {}
        val track = TrackIdentity.choose(sessionTitle, sessionArtist, notifTitle, notifText) ?: return
        val store = MollyApp.instance.store
        val label = appLabel(sbn.packageName)
        store.noteApp(sbn.packageName, label)
        // Always the launcher icon. The notification smallIcon is usually a white status-bar glyph.
        AppIcons.saveLauncherIcon(this, sbn.packageName)
        AppIcons.saveNotificationIcon(this, sbn.packageName, n.smallIcon)
        val artBmp = extractArtwork(n)
        val playing = isPlaying(n)
        val pkg = sbn.packageName
        var newId: Long? = null
        var lookup: Pair<String, String>? = null
        synchronized(active) {
            val now = System.currentTimeMillis()
            val cur = active[pkg]
            val unresolved = track.overlay && TrackIdentity.isCredit(track.title)
            if (unresolved) {
                // A credit line with no recoverable song: keep whatever song is current, never record the credit.
                if (cur != null) {
                    cur.advance(now)
                    if (cur.removedAt != 0L) { cur.removedAt = 0L; cur.lastTick = now }
                    cur.playing = playing
                    store.updatePlayDuration(cur.id, (cur.listenedMs / 1000).toInt())
                }
                publishNowPlaying(pkg, label, track.title, track.artist, playing, positionMs, speed, durationMs)
                return
            }
            if (cur != null) {
                val resumedRecently = cur.removedAt == 0L || now - cur.removedAt <= RESUME_GRACE_MS
                if (TrackIdentity.sameSong(cur.title, cur.artist, track.title, track.artist) && resumedRecently) {
                    cur.advance(now)
                    if (cur.removedAt != 0L) { cur.removedAt = 0L; cur.lastTick = now }
                    cur.playing = playing
                    if (cur.artist.isBlank() && track.artist.isNotBlank()) {
                        cur.artist = track.artist
                        store.updatePlayInfo(cur.id, cur.title, cur.artist)
                    }
                    store.updatePlayDuration(cur.id, (cur.listenedMs / 1000).toInt())
                    if (mediaId != null) store.updatePlayMediaId(cur.id, mediaId)
                    if (artBmp != null) savePlayArt(cur.id, artBmp)?.let { store.updatePlayArt(cur.id, it) }
                    publishNowPlaying(pkg, label, track.title, track.artist, playing, positionMs, speed, durationMs)
                    return
                }
                cur.advance(now)
                store.updatePlayDuration(cur.id, (cur.listenedMs / 1000).toInt())
            }
            val id = now
            val artPath = artBmp?.let { savePlayArt(id, it) }
            store.recordPlay(Play(id, track.title, track.artist, "", "Unknown", pkg, label, now, 0, false, artPath = artPath, mediaId = mediaId))
            active[pkg] = Active(id, track.title, track.artist, 0, now, playing)
            newId = id
            lookup = track.title to track.artist
        }
        restartTicker()
        val id = newId
        val l = lookup
        if (id != null && l != null) lookupGenreAsync(id, l.first, l.second, mediaId, pkg)
        publishNowPlaying(pkg, label, track.title, track.artist, playing, positionMs, speed, durationMs)
    }

    private fun publishNowPlaying(
        pkg: String, label: String, title: String, artist: String, playing: Boolean,
        positionMs: Long, speed: Float, durationMs: Long,
    ) {
        val cur = synchronized(active) { active[pkg] } ?: return
        val previousPosition = if (NowPlaying.pkg == pkg && NowPlaying.active) NowPlaying.positionNow() else 0L
        val previousDuration = if (NowPlaying.pkg == pkg) NowPlaying.durationMs else 0L
        // Pausing is still a useful now-playing state: retain it with a resume button while open.
        NowPlaying.update(cur.id, pkg, label, cur.title.ifBlank { title }, cur.artist.ifBlank { artist },
            playing, if (positionMs >= 0) positionMs else previousPosition, speed,
            if (durationMs > 0L) durationMs else previousDuration)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        synchronized(active) {
            val cur = active[sbn.packageName] ?: return
            val now = System.currentTimeMillis()
            cur.advance(now)
            MollyApp.instance.store.updatePlayDuration(cur.id, (cur.listenedMs / 1000).toInt())
            // Keep it for a short while: players often remove and repost the media notification
            // when its content changes. If the same song comes back, it continues this record.
            cur.removedAt = now
            cur.playing = false
        }
        NowPlaying.pause(sbn.packageName)
    }

    private fun lookupGenreAsync(playId: Long, title: String, artist: String, mediaId: String? = null, pkg: String = "") {
        genreExecutor.execute { lookupAndUpdate(playId, title, artist, mediaId, pkg) }
    }

    /** First element of a CharSequence array extra, else the single CharSequence. Like Tasker %antitle1. */
    private fun firstExtra(extras: android.os.Bundle, key: String): String {
        val arr = runCatching { extras.getCharSequenceArray(key) }.getOrNull()
        if (arr != null) {
            for (c in arr) {
                val t = c?.toString()?.trim().orEmpty()
                if (t.isNotEmpty()) return t
            }
        }
        return extras.getCharSequence(key)?.toString()?.trim().orEmpty()
    }

    private fun isPlaying(n: Notification): Boolean {
        return try {
            val token = n.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION) ?: return true
            val c = MediaController(this, token)
            val st = c.playbackState?.state ?: return true
            st == PlaybackState.STATE_PLAYING
        } catch (e: Exception) { true }
    }

    private fun appLabel(pkg: String): String = try {
        packageManager.getApplicationLabel(packageManager.getApplicationInfo(pkg, 0)).toString()
    } catch (e: Exception) { pkg }

    /** Album art from the media session, else the notification large icon. Never invents a cover. */
    private fun extractArtwork(n: Notification): Bitmap? {
        try {
            val token = n.extras.getParcelable<MediaSession.Token>(Notification.EXTRA_MEDIA_SESSION)
            if (token != null) {
                val md = MediaController(this, token).metadata
                if (md != null) {
                    val fromMeta = md.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
                        ?: md.getBitmap(MediaMetadata.METADATA_KEY_ART)
                        ?: md.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
                    if (fromMeta != null) return fromMeta
                }
            }
        } catch (_: Exception) {}
        try {
            n.getLargeIcon()?.loadDrawable(this)?.let { dr ->
                val w = dr.intrinsicWidth.coerceAtLeast(1)
                val h = dr.intrinsicHeight.coerceAtLeast(1)
                val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                val c = android.graphics.Canvas(bmp)
                dr.setBounds(0, 0, w, h)
                dr.draw(c)
                return bmp
            }
        } catch (_: Exception) {}
        @Suppress("DEPRECATION")
        return try { n.extras.getParcelable(Notification.EXTRA_LARGE_ICON_BIG) as? Bitmap } catch (_: Exception) { null }
            ?: try { n.extras.getParcelable(Notification.EXTRA_LARGE_ICON) as? Bitmap } catch (_: Exception) { null }
    }

    private fun savePlayArt(playId: Long, bmp: Bitmap): String? {
        return try {
            val dir = File(filesDir, "play_art").also { it.mkdirs() }
            val f = File(dir, "$playId.jpg")
            if (f.exists()) return f.absolutePath
            // Downscale very large covers so the list stays light.
            val max = 256
            val scaled = if (bmp.width > max || bmp.height > max) {
                val s = max.toFloat() / maxOf(bmp.width, bmp.height)
                Bitmap.createScaledBitmap(bmp, (bmp.width * s).toInt().coerceAtLeast(1), (bmp.height * s).toInt().coerceAtLeast(1), true)
            } else bmp
            f.outputStream().use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 88, out) }
            f.absolutePath
        } catch (_: Exception) { null }
    }

    companion object {
        private const val RESUME_GRACE_MS = 20_000L
        private val genreExecutor = Executors.newSingleThreadExecutor()
        private val retryAttempts = mutableSetOf<Long>()

        fun hasAccess(ctx: Context): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)

        /** Backfill old Unknown rows and NetEase song ids once per process; manual labels stay protected. */
        fun retryUnknownGenres() {
            val pending = MollyApp.instance.store.plays.filter { p ->
                val unknown = p.genre.isBlank() || p.genre.equals("Unknown", ignoreCase = true)
                val missingNeteaseId = p.app == "com.netease.cloudmusic" && p.mediaId?.trim()?.toLongOrNull() == null
                (unknown || missingNeteaseId) && synchronized(retryAttempts) { retryAttempts.add(p.id) }
            }
            pending.forEach { p ->
                genreExecutor.execute { lookupAndUpdate(p.id, p.title, p.artist, p.mediaId, p.app) }
            }
        }

        private fun lookupAndUpdate(playId: Long, title: String, artist: String, mediaId: String?, pkg: String) {
            val store = MollyApp.instance.store
            val netease = runCatching { NeteaseGenre.lookup(title, artist, mediaId) }.getOrNull()
            if (netease != null) {
                store.updatePlayGenre(
                    playId, netease.genre, netease.source, netease.confidence, netease.genres,
                    mediaId = if (pkg == "com.netease.cloudmusic") netease.songId.toString() else null,
                )
                return
            }
            if (pkg.contains("youtube", ignoreCase = true)) {
                val youtube = runCatching { YoutubeGenre.lookup(mediaId) }.getOrNull() ?: return
                store.updatePlayGenre(playId, youtube.genre, youtube.source, youtube.confidence, youtube.genres)
            }
        }
    }
}
