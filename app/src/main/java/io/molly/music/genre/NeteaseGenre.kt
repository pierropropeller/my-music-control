package io.molly.music.genre

import io.molly.music.data.splitGenreTags
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets

/**
 * Looks up song genre from NetEase Cloud Music 音乐百科 (song play-about page).
 * Flow matches Molly's previous experimental app:
 * 1) optional MediaSession mediaId (when from 網易雲)
 * 2) cloudsearch by title + artist → song id
 * 3) play/about block page → creativeType songTag titles
 * Returns null when lookup fails — never invents a genre.
 */
object NeteaseGenre {
    data class Result(
        val genre: String,
        val genres: List<String>,
        val songId: Long,
        val matchedTitle: String,
        val matchedArtist: String,
        val confidence: Int,
        val source: String = "網易雲",
    )

    fun lookup(title: String, artist: String, mediaId: String? = null): Result? {
        val t = title.trim()
        if (t.isEmpty()) return null
        val a = artist.trim()

        // Prefer a numeric media id from the player (網易雲 often puts song id here).
        mediaId?.trim()?.toLongOrNull()?.takeIf { it > 0L }?.let { sid ->
            val tags = songTags(sid) ?: return@let
            if (tags.isNotEmpty()) {
                return Result(
                    genre = tags.first(),
                    genres = tags,
                    songId = sid,
                    matchedTitle = t,
                    matchedArtist = a,
                    confidence = 95,
                    source = "網易雲",
                )
            }
        }

        val query = listOf(t, a).filter { it.isNotEmpty() }.joinToString(" ")
        val songs = search(query) ?: return null
        if (songs.isEmpty()) return null
        val best = pickBest(songs, t, a) ?: return null
        val tags = songTags(best.id) ?: return null
        if (tags.isEmpty()) return null
        return Result(
            genre = tags.first(),
            genres = tags,
            songId = best.id,
            matchedTitle = best.title,
            matchedArtist = best.artists,
            confidence = best.score,
            source = "網易雲",
        )
    }

    private data class Hit(val id: Long, val title: String, val artists: String, val score: Int)

    private fun search(q: String): List<Hit>? {
        return try {
            val url = "https://music.163.com/api/cloudsearch/pc?s=" +
                URLEncoder.encode(q, "UTF-8") + "&type=1&limit=8&offset=0"
            val body = httpGet(url) ?: return null
            val arr = JSONObject(body).optJSONObject("result")?.optJSONArray("songs") ?: return emptyList()
            buildList {
                for (i in 0 until arr.length()) {
                    val s = arr.getJSONObject(i)
                    val id = s.optLong("id")
                    if (id <= 0L) continue
                    val name = s.optString("name")
                    val arts = s.optJSONArray("ar") ?: s.optJSONArray("artists")
                    val artistNames = buildList {
                        if (arts != null) for (j in 0 until arts.length()) {
                            add(arts.getJSONObject(j).optString("name"))
                        }
                    }.filter { it.isNotBlank() }
                    add(Hit(id, name, artistNames.joinToString(" / "), 0))
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * Require a real title contribution. When artist is given, also require artist
     * overlap (or 原唱 appearing in the hit title). Never accept artist-only hits.
     */
    private fun pickBest(songs: List<Hit>, title: String, artist: String): Hit? {
        val nt = normalizeTitle(title)
        val na = normalizeKeep(artist)
        var best: Hit? = null
        var bestScore = -1
        for ((index, s) in songs.withIndex()) {
            val st = normalizeTitle(s.title)
            val sa = normalizeKeep(s.artists)
            val titlePts = when {
                st == nt -> 60
                nt.isNotEmpty() && (st.contains(nt) || nt.contains(st)) -> 35
                else -> 0
            }
            if (titlePts == 0) continue
            if (na.isNotEmpty() && !artistOk(na, sa, "")) continue
            val score = titlePts + (if (na.isNotEmpty()) 35 else 10) + (8 - index).coerceAtLeast(0)
            if (score > bestScore) {
                bestScore = score
                best = s.copy(score = score.coerceIn(0, 99))
            }
        }
        return if (best != null && bestScore >= 35) best else null
    }

    private fun artistOk(na: String, sa: String, titleFull: String): Boolean {
        // Only match on the hit's artist field — do not treat 「原唱: X」 covers as X.
        if (sa.contains(na) || na.contains(sa)) return true
        val partsA = na.split(" ").filter { it.length >= 2 }
        val partsB = sa.split(" ").filter { it.length >= 2 }
        return partsA.any { x -> partsB.any { y -> x.contains(y) || y.contains(x) } }
    }

    private fun songTags(songId: Long): List<String>? {
        return try {
            val url = "https://interface3.music.163.com/api/song/play/about/block/page?songId=$songId"
            val body = httpGet(url) ?: return null
            val root = JSONObject(body)
            if (root.optInt("code", 0) != 200) return null
            val blocks = root.optJSONObject("data")?.optJSONArray("blocks") ?: return emptyList()
            val tags = mutableListOf<String>()
            for (i in 0 until blocks.length()) {
                val creatives = blocks.getJSONObject(i).optJSONArray("creatives") ?: continue
                for (j in 0 until creatives.length()) {
                    val c = creatives.getJSONObject(j)
                    if (c.optString("creativeType") != "songTag") continue
                    val resources = c.optJSONArray("resources") ?: continue
                    for (k in 0 until resources.length()) {
                        val title = resources.getJSONObject(k)
                            .optJSONObject("uiElement")
                            ?.optJSONObject("mainTitle")
                            ?.optString("title")
                            ?.trim()
                            .orEmpty()
                        if (title.isNotEmpty()) tags.add(title)
                    }
                }
            }
            val genreTags = tags.flatMap { splitGenreTags(it) }.distinct()
            if (genreTags.isNotEmpty()) return genreTags

            // Unknown fallback: the same 音乐百科 page exposes 歌曲詳情 → 語種 as
            // creativeType=language / uiElement.textLinks[].text (for example 纯音乐).
            val languages = mutableListOf<String>()
            for (i in 0 until blocks.length()) {
                val creatives = blocks.getJSONObject(i).optJSONArray("creatives") ?: continue
                for (j in 0 until creatives.length()) {
                    val c = creatives.getJSONObject(j)
                    if (c.optString("creativeType") != "language") continue
                    val links = c.optJSONObject("uiElement")?.optJSONArray("textLinks") ?: continue
                    for (k in 0 until links.length()) {
                        val text = links.getJSONObject(k).optString("text").trim()
                        if (text.isNotEmpty()) languages.add(text)
                    }
                }
            }
            languages.distinct()
        } catch (_: Exception) {
            null
        }
    }

    /** Strip parenthetical remaster notes for title compare. */
    private fun normalizeTitle(s: String): String {
        var out = s.lowercase()
        out = out.replace(Regex("[（(].*?[）)]"), " ")
        out = out.replace(Regex("[^a-z0-9\u4e00-\u9fff]+"), " ")
        return out.trim()
    }

    /** Keep parenthetical text (原唱) so artist checks can see it in titles. */
    private fun normalizeKeep(s: String): String {
        var out = s.lowercase()
        out = out.replace(Regex("[^a-z0-9\u4e00-\u9fff]+"), " ")
        return out.trim()
    }

    private fun httpGet(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) MollyMusic/0.1.0")
            setRequestProperty("Referer", "https://music.163.com")
        }
        return try {
            if (conn.responseCode !in 200..299) null
            else conn.inputStream.bufferedReader(StandardCharsets.UTF_8).use { it.readText() }
        } catch (_: Exception) {
            null
        } finally {
            conn.disconnect()
        }
    }
}
