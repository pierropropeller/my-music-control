package io.molly.music.genre

import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.nio.charset.StandardCharsets

/** Best-effort uploader keywords from the public watch page's own player response. */
object YoutubeGenre {
    data class Result(
        val genre: String,
        val genres: List<String>,
        val videoId: String,
        val confidence: Int = 90,
        val source: String = "YouTube 上傳者標籤",
    )

    fun lookup(mediaId: String?): Result? {
        val id = videoId(mediaId) ?: return null
        val body = httpGet("https://www.youtube.com/watch?v=$id&hl=zh-HK") ?: return null
        val player = playerResponse(body) ?: return null
        val details = player.optJSONObject("videoDetails") ?: return null
        // A direct media id is required; never search by title and risk tagging a different upload.
        if (details.optString("videoId") != id) return null
        val raw = details.optJSONArray("keywords") ?: return null
        val tags = buildList {
            for (i in 0 until raw.length()) {
                val tag = raw.optString(i).trim()
                if (tag.isNotEmpty()) add(tag)
            }
        }.distinct()
        if (tags.isEmpty()) return null
        return Result(tags.first(), tags, id)
    }

    private fun videoId(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (Regex("^[A-Za-z0-9_-]{11}$").matches(value)) return value
        return Regex("(?:[?&]v=|youtu\\.be/|/(?:shorts|embed|live)/)([A-Za-z0-9_-]{11})")
            .find(value)?.groupValues?.get(1)
    }

    /** Find a complete JSON object without a greedy regex cutting at a nested brace. */
    private fun playerResponse(html: String): JSONObject? {
        var from = 0
        while (from < html.length) {
            val marker = html.indexOf("ytInitialPlayerResponse", from)
            if (marker < 0) return null
            val start = html.indexOf('{', marker + "ytInitialPlayerResponse".length)
            if (start < 0 || start - marker > 160) return null
            val end = jsonObjectEnd(html, start) ?: return null
            val parsed = runCatching { JSONObject(html.substring(start, end + 1)) }.getOrNull()
            if (parsed?.has("videoDetails") == true) return parsed
            from = end + 1
        }
        return null
    }

    private fun jsonObjectEnd(text: String, start: Int): Int? {
        var depth = 0
        var quoted = false
        var escaped = false
        for (i in start until text.length) {
            val c = text[i]
            if (quoted) {
                if (escaped) escaped = false
                else if (c == '\\') escaped = true
                else if (c == '"') quoted = false
                continue
            }
            when (c) {
                '"' -> quoted = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return null
    }

    private fun httpGet(url: String): String? {
        val conn = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 8000
            readTimeout = 8000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 Chrome/131.0 Mobile Safari/537.36")
            setRequestProperty("Accept-Language", "zh-HK,zh;q=0.9,en;q=0.8")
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
