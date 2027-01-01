package io.molly.music.capture

/**
 * Works out the real song behind a media notification.
 *
 * Molly's Tasker rule: use the first notification title (%antitle1) and the first
 * notification text (%antext1). That matches what she sees on the shade. Prefer
 * those over media-session metadata, which 網易雲 often fills with artist/album.
 *
 * When the title is a lyric or credit line (作词: …), recover the song from the
 * text "Song - Artist" or fall back to the session title if it looks like a song.
 */
object TrackIdentity {
    data class Track(val title: String, val artist: String, val overlay: Boolean)

    private val credit = Regex(
        "^(作词|作詞|作曲|编曲|編曲|制作人|製作人|制作|製作|混音|录音|錄音|监制|監製|出品|和声|和聲|合声|弦乐|吉他|贝斯|鼓|词|詞|曲|OP|SP|Lyrics by|Written by|Composed by|Produced by|Arranged by)\\s*[:：]",
        RegexOption.IGNORE_CASE,
    )
    private val seps = listOf(" - ", " – ", " — ", " − ")

    fun isCredit(title: String) = credit.containsMatchIn(title.trim())

    fun norm(s: String) = s.trim().lowercase().replace(Regex("\\s+"), " ")

    /** "Song - Artist" → (Song, Artist), split at the last separator so titles may contain " - ". */
    fun splitSongArtist(text: String): Pair<String, String>? {
        var best = -1
        var len = 0
        for (s in seps) {
            val i = text.lastIndexOf(s)
            if (i > best) { best = i; len = s.length }
        }
        if (best <= 0) return null
        val left = text.substring(0, best).trim()
        val right = text.substring(best + len).trim()
        if (left.isEmpty() || right.isEmpty()) return null
        return left to right
    }

    /** Resolve one (title, text) pair from a notification or its media session. */
    fun resolvePair(title: String, text: String): Track {
        val t = title.trim()
        val a = text.trim()
        val split = splitSongArtist(a)
        if (split != null && norm(split.first) != norm(t)) {
            // Text line names a different song than the title: the title is a lyric / credit line.
            return Track(split.first, split.second, overlay = true)
        }
        if (isCredit(t)) return Track(t, a, overlay = true)
        return Track(t, a, overlay = false)
    }

    /**
     * Tasker-style: notification title/text win. Session is only a fallback when the
     * notification has no title, or when the title is a lyric/credit line.
     */
    fun choose(sessionTitle: String?, sessionArtist: String?, notifTitle: String, notifText: String): Track? {
        val nt = notifTitle.trim()
        val nx = notifText.trim()
        val st = sessionTitle?.trim().orEmpty()
        val sa = sessionArtist?.trim().orEmpty()

        if (nt.isNotEmpty()) {
            if (isCredit(nt)) {
                // Credit / lyric title: recover song from "Song - Artist" text, else session.
                splitSongArtist(nx)?.let { (song, artist) ->
                    return Track(song, artist, overlay = true)
                }
                val fromText = resolvePair(nt, nx)
                if (fromText.overlay && !isCredit(fromText.title)) return fromText
                if (st.isNotEmpty() && !isCredit(st)) return Track(st, sa.ifBlank { nx }, overlay = true)
                return Track(nt, nx, overlay = true)
            }
            // Normal shade line — same as %antitle1 / %antext1.
            return Track(nt, nx, overlay = false)
        }

        if (st.isNotEmpty()) {
            if (isCredit(st)) {
                splitSongArtist(sa)?.let { return Track(it.first, it.second, overlay = true) }
                splitSongArtist(nx)?.let { return Track(it.first, it.second, overlay = true) }
                return Track(st, sa.ifBlank { nx }, overlay = true)
            }
            return Track(st, sa.ifBlank { nx }, overlay = false)
        }

        if (nx.isNotEmpty()) return Track(nx, "", overlay = false)
        return null
    }

    fun sameSong(titleA: String, artistA: String, titleB: String, artistB: String): Boolean {
        if (norm(titleA) != norm(titleB)) return false
        if (artistA.isBlank() || artistB.isBlank()) return true
        return norm(artistA) == norm(artistB)
    }
}
