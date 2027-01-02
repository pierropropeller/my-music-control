package io.molly.music.data

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.concurrent.Executors
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

data class Play(
    val id: Long,
    val title: String,
    val artist: String,
    val album: String,
    val genre: String,
    val app: String,
    val appLabel: String,
    val startMs: Long,
    val listenedSec: Int,
    val sample: Boolean = false,
    val genreSource: String = "",
    val genreConfidence: Int = 0,
    /** Local path to notification / media-session artwork. Null when none was saved. */
    val artPath: String? = null,
    /** Every raw genre returned by the provider; older saves only have the joined [genre] string. */
    val genres: List<String> = emptyList(),
    /** Player-owned id, retained so provider-specific fallbacks can retry without fuzzy search. */
    val mediaId: String? = null,
)

data class Playlist(
    val id: String,
    var name: String,
    var link: String,
    var genres: MutableList<String>,
    var color: Int,
    var icon: String,
    var coverPath: String? = null,
)

/**
 * Slot fields are Compose state so the scene editor redraws the moment a toggle,
 * time or playlist changes. Plain vars on a data class were mutated in place and
 * SlotCard skipped recomposition (same class of bug as the app-list switch).
 */
class Slot(
    allDay: Boolean = true,
    startMin: Int = -1,
    endMin: Int = -1,
    days: Set<Int> = emptySet(), // 1=Mon .. 7=Sun
    playlistId: String? = null,
) {
    var allDay by mutableStateOf(allDay)
    var startMin by mutableIntStateOf(startMin)
    var endMin by mutableIntStateOf(endMin)
    var days by mutableStateOf(days.toSet())
    var playlistId by mutableStateOf(playlistId)

    fun copy(
        allDay: Boolean = this.allDay,
        startMin: Int = this.startMin,
        endMin: Int = this.endMin,
        days: Set<Int> = this.days,
        playlistId: String? = this.playlistId,
    ) = Slot(allDay, startMin, endMin, days.toSet(), playlistId)
}

data class Scene(
    val id: String,
    var name: String,
    var icon: String,
    var enabled: Boolean = true,
    var wifi: MutableList<String> = mutableListOf(),
    var device: String? = null,
    /** 0.1.7: several devices. Any one connecting counts. [device] stays as the first, for older code. */
    var devices: MutableList<String> = mutableListOf(),
    var slots: MutableList<Slot> = mutableListOf(),
    var noBt: String = "notify",      // notify | speaker | none
    var whilePlaying: String = "after", // after | now | keep
    var leaveMin: Int = 3,
    /** 0.1.3 「自動設媒體音量」. Off by default so updating does not change her volume. */
    var autoVolume: Boolean = false,
    var volumePct: Int = 40,
) {
    fun deviceNames(): List<String> = (devices + listOfNotNull(device)).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}

class AppEntry(val pkg: String, label: String, included: Boolean) {
    // Observable, so the 「放進記錄的 app」 switch redraws the moment it is toggled.
    var label: String by mutableStateOf(label)
    var included: Boolean by mutableStateOf(included)
}

/** 0.1.7 歸類標籤: small genres merged into one big label on the records page. */
class GenreGroup(name: String, members: List<String> = emptyList()) {
    var name by mutableStateOf(name)
    var members by mutableStateOf(members.toList())
}

/** Split provider tag lists and legacy joined strings without breaking names such as Hip-Hop. */
fun splitGenreTags(raw: String): List<String> {
    val normalized = raw.trim().replace(Regex("(?<=[\\u4e00-\\u9fff])-|-(?=[\\u4e00-\\u9fff])"), " · ")
    return normalized.split(Regex("\\s*[·•]\\s*"))
        .map { it.trim() }
        .filter { it.isNotEmpty() }
        .distinct()
}

const val WIRED_HEADPHONES = "有線耳機"

data class MutePlace(
    val id: String,
    var name: String,
    var wifi: String,
    var mode: String = "dnd",   // dnd | media
    var restoreMin: Int = 1,
    /** 0.1.3: each place card has its own switch. */
    var enabled: Boolean = true,
    /** All SSIDs of this place (0.1.2+). Empty on places saved by older versions, which only have [wifi]. */
    var wifis: MutableList<String> = mutableListOf(),
) {
    /** Every network that counts as this place. Any one of them matches. */
    fun networks(): List<String> = (listOf(wifi) + wifis).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
}

class Store(private val ctx: Context) {
    private val file = File(ctx.filesDir, "mollymusic.json")
    var version by mutableIntStateOf(0)
        private set

    val plays = mutableStateListOf<Play>()
    val playlists = mutableStateListOf<Playlist>()
    val scenes = mutableStateListOf<Scene>()
    val apps = mutableStateListOf<AppEntry>()
    val recentSearches = mutableStateListOf<String>()
    val genres = mutableStateListOf<String>()
    /** 0.1.7 歸類標籤 groups, in display order. */
    val genreGroups = mutableStateListOf<GenreGroup>()
    /** 0.1.7: manual genre for a song, key = songKey(title, artist). Applied to later plays of that song. */
    val songGenres = mutableStateMapOf<String, String>()
    val accounts = mutableStateMapOf<String, Boolean>() // B站, YouTube -> logged in (local flag only)

    // 記錄設定
    var weekStart by mutableIntStateOf(1)          // 1 Monday .. 7 Sunday
    var stripShows by mutableStateOf("count")   // count | duration
    var skipSec by mutableIntStateOf(30)
    var showSkipped by mutableStateOf(false)
    var showPlayApp by mutableStateOf(false)
    // 0.1.3 記錄設定 「每條記錄顯示什麼」
    var showArtist by mutableStateOf(true)
    var showGenre by mutableStateOf(true)
    var showDuration by mutableStateOf(true)
    /** Record app badge style, Molly's extra option (not in mockup): launcher | notification. */
    var appBadgeStyle by mutableStateOf("launcher")

    // Last scene that fired, for the 播放中 page 「觸發場景」.
    var lastSceneId by mutableStateOf<String?>(null)
    var lastSceneAtMs by mutableStateOf(0L)

    // 靜音 fixed card (13:58: always rule + location overrides)
    var muteEnabled by mutableStateOf(true)
    var muteAlwaysMode by mutableStateOf("none")   // dnd | media | ringer | none ; 0.1.7 default 不靜音
    var muteKeepRinger by mutableStateOf(true)
    var muteRestoreMin by mutableIntStateOf(8)
    val mutePlaces = mutableStateListOf<MutePlace>()

    // 同步和備份
    var autoBackup by mutableStateOf(false)
    var lastBackupMs by mutableStateOf(0L)

    // 通知
    var notifPrompt by mutableStateOf(true)
    var notifCover by mutableStateOf(true)
    var notifSound by mutableStateOf(false)

    // 外觀
    var appearance by mutableStateOf("system") // system | light | dark

    // 歌單 layout
    var playlistGrid by mutableStateOf(true)

    var seeded = false
    private var pendingSave = false

    init { load() }

    // Saving writes the whole history file, so it runs on a background thread and is coalesced.
    // The UI thread only bumps [version]; screens read observable fields (or version) and redraw at once.
    private val saveExecutor = Executors.newSingleThreadExecutor()
    private val mainHandler = Handler(Looper.getMainLooper())
    private val saveRunnable = Runnable { saveExecutor.execute { save() } }

    private fun changed() { version++; scheduleSave() }

    fun scheduleSave() {
        mainHandler.removeCallbacks(saveRunnable)
        mainHandler.postDelayed(saveRunnable, 400)
    }

    /** Write pending changes now (e.g. when the app goes to the background). */
    fun flush() {
        mainHandler.removeCallbacks(saveRunnable)
        saveExecutor.execute { save() }
    }
    fun touch() = changed()

    // ---------- persistence ----------
    fun toJson(): JSONObject {
        val o = JSONObject()
        o.put("weekStart", weekStart); o.put("stripShows", stripShows); o.put("skipSec", skipSec)
        o.put("showSkipped", showSkipped); o.put("showPlayApp", showPlayApp)
        o.put("showArtist", showArtist); o.put("showGenre", showGenre); o.put("showDuration", showDuration)
        o.put("appBadgeStyle", appBadgeStyle)
        o.put("lastSceneId", lastSceneId ?: JSONObject.NULL); o.put("lastSceneAtMs", lastSceneAtMs)
        o.put("muteEnabled", muteEnabled); o.put("muteAlwaysMode", muteAlwaysMode); o.put("muteKeepRinger", muteKeepRinger); o.put("muteRestoreMin", muteRestoreMin)
        o.put("mutePlaces", JSONArray().also { a -> mutePlaces.forEach { p ->
            a.put(JSONObject().put("id", p.id).put("name", p.name).put("wifi", p.networks().firstOrNull() ?: p.wifi).put("wifis", JSONArray(p.networks())).put("mode", p.mode).put("restoreMin", p.restoreMin).put("enabled", p.enabled)) } })
        o.put("autoBackup", autoBackup); o.put("lastBackupMs", lastBackupMs)
        o.put("notifPrompt", notifPrompt); o.put("notifCover", notifCover); o.put("notifSound", notifSound)
        o.put("appearance", appearance); o.put("playlistGrid", playlistGrid); o.put("seeded", seeded)
        o.put("recent", JSONArray(recentSearches)); o.put("genres", JSONArray(genres))
        o.put("genreGroups", JSONArray().also { a -> genreGroups.forEach { g -> a.put(JSONObject().put("name", g.name).put("members", JSONArray(g.members))) } })
        o.put("songGenres", JSONObject().also { m -> songGenres.forEach { (k, v) -> m.put(k, v) } })
        val acc = JSONObject(); accounts.forEach { (k, v) -> acc.put(k, v) }; o.put("accounts", acc)
        o.put("apps", JSONArray().also { a -> apps.forEach { a.put(JSONObject().put("pkg", it.pkg).put("label", it.label).put("included", it.included)) } })
        o.put("plays", JSONArray().also { a -> plays.forEach { p ->
            a.put(JSONObject().put("id", p.id).put("title", p.title).put("artist", p.artist).put("album", p.album)
                .put("genre", p.genre).put("genres", JSONArray(rawGenres(p))).put("app", p.app).put("appLabel", p.appLabel).put("startMs", p.startMs)
                .put("listenedSec", p.listenedSec).put("sample", p.sample)
                .put("genreSource", p.genreSource).put("genreConfidence", p.genreConfidence)
                .put("artPath", p.artPath ?: JSONObject.NULL).put("mediaId", p.mediaId ?: JSONObject.NULL)) } })
        o.put("playlists", JSONArray().also { a -> playlists.forEach { p ->
            a.put(JSONObject().put("id", p.id).put("name", p.name).put("link", p.link).put("genres", JSONArray(p.genres))
                .put("color", p.color).put("icon", p.icon).put("coverPath", p.coverPath ?: JSONObject.NULL)) } })
        o.put("scenes", JSONArray().also { a -> scenes.forEach { s ->
            val so = JSONObject().put("id", s.id).put("name", s.name).put("icon", s.icon).put("enabled", s.enabled)
                .put("wifi", JSONArray(s.wifi)).put("device", s.device ?: JSONObject.NULL).put("devices", JSONArray(s.deviceNames()))
                .put("noBt", s.noBt).put("whilePlaying", s.whilePlaying).put("leaveMin", s.leaveMin)
                .put("autoVolume", s.autoVolume).put("volumePct", s.volumePct)
            so.put("slots", JSONArray().also { sa -> s.slots.forEach { sl ->
                sa.put(JSONObject().put("allDay", sl.allDay).put("startMin", sl.startMin).put("endMin", sl.endMin)
                    .put("days", JSONArray(sl.days.toList())).put("playlistId", sl.playlistId ?: JSONObject.NULL)) } })
            a.put(so) } })
        return o
    }

    fun fromJson(o: JSONObject, keepSeedFlag: Boolean = false) {
        pendingSave = false
        weekStart = o.optInt("weekStart", 1); stripShows = o.optString("stripShows", "count"); skipSec = o.optInt("skipSec", 30)
        showSkipped = o.optBoolean("showSkipped", false); showPlayApp = o.optBoolean("showPlayApp", false)
        showArtist = o.optBoolean("showArtist", true); showGenre = o.optBoolean("showGenre", true); showDuration = o.optBoolean("showDuration", true)
        appBadgeStyle = if (o.optString("appBadgeStyle", "launcher") == "notification") "notification" else "launcher"
        lastSceneId = if (o.isNull("lastSceneId")) null else o.optString("lastSceneId", "").ifBlank { null }
        lastSceneAtMs = o.optLong("lastSceneAtMs", 0L)
        muteEnabled = o.optBoolean("muteEnabled", true)
        // Older saves always stored a mode, so only a fresh install gets the new 不靜音 default.
        muteAlwaysMode = o.optString("muteAlwaysMode", "media")
        muteKeepRinger = o.optBoolean("muteKeepRinger", true)
        muteRestoreMin = o.optInt("muteRestoreMin", 8)
        mutePlaces.clear()
        o.optJSONArray("mutePlaces")?.let { a -> for (i in 0 until a.length()) {
            val x = a.getJSONObject(i)
            val mp = MutePlace(x.optString("id", newId()), x.optString("name"), x.optString("wifi"), x.optString("mode", "dnd"), x.optInt("restoreMin", 1))
            mp.enabled = x.optBoolean("enabled", true)
            x.optJSONArray("wifis")?.let { w -> for (j in 0 until w.length()) mp.wifis.add(w.getString(j)) }
            mutePlaces.add(mp)
        } }
        // migrate old muteWifi list
        if (mutePlaces.isEmpty()) {
            o.optJSONArray("muteWifi")?.let { w -> for (i in 0 until w.length()) {
                val ssid = w.getString(i)
                mutePlaces.add(MutePlace(newId(), if (ssid == "Office-HK") "公司" else ssid, ssid, "dnd", 1))
            } }
        }
        autoBackup = o.optBoolean("autoBackup", false); lastBackupMs = o.optLong("lastBackupMs", 0L)
        notifPrompt = o.optBoolean("notifPrompt", true); notifCover = o.optBoolean("notifCover", true); notifSound = o.optBoolean("notifSound", false)
        appearance = o.optString("appearance", "system"); playlistGrid = o.optBoolean("playlistGrid", true)
        if (!keepSeedFlag) seeded = o.optBoolean("seeded", false)
        recentSearches.clear(); o.optJSONArray("recent")?.let { for (i in 0 until it.length()) recentSearches.add(it.getString(i)) }
        genres.clear(); o.optJSONArray("genres")?.let { for (i in 0 until it.length()) genres.add(it.getString(i)) }
        genreGroups.clear()
        o.optJSONArray("genreGroups")?.let { a -> for (i in 0 until a.length()) {
            val g = a.getJSONObject(i)
            val members = mutableListOf<String>()
            g.optJSONArray("members")?.let { m -> for (j in 0 until m.length()) members.add(m.getString(j)) }
            genreGroups.add(GenreGroup(g.optString("name"), members))
        } }
        songGenres.clear()
        o.optJSONObject("songGenres")?.let { m -> m.keys().forEach { k -> songGenres[k] = m.getString(k) } }
        accounts.clear(); o.optJSONObject("accounts")?.let { a -> a.keys().forEach { k -> accounts[k] = a.getBoolean(k) } }
        apps.clear(); o.optJSONArray("apps")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i); apps.add(AppEntry(x.getString("pkg"), x.getString("label"), x.optBoolean("included", true))) } }
        plays.clear(); o.optJSONArray("plays")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i)
            val rawGenre = x.optString("genre")
            if (rawGenre.isBlank()) pendingSave = true
            val savedGenres = mutableListOf<String>()
            x.optJSONArray("genres")?.let { tags ->
                for (j in 0 until tags.length()) savedGenres.addAll(splitGenreTags(tags.optString(j)))
            }
            val parsedGenres = (if (savedGenres.isEmpty()) splitGenreTags(rawGenre) else savedGenres).distinct()
            plays.add(Play(x.getLong("id"), x.getString("title"), x.optString("artist"), x.optString("album"),
                rawGenre.ifBlank { "Unknown" },
                x.optString("app"), x.optString("appLabel"), x.getLong("startMs"), x.optInt("listenedSec"), x.optBoolean("sample"),
                x.optString("genreSource"), x.optInt("genreConfidence"),
                if (x.isNull("artPath")) null else x.optString("artPath").ifBlank { null }, parsedGenres,
                mediaId = if (x.isNull("mediaId")) null else x.optString("mediaId").ifBlank { null })) } }
        playlists.clear(); o.optJSONArray("playlists")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i)
            val gs = mutableListOf<String>(); x.optJSONArray("genres")?.let { g -> for (j in 0 until g.length()) gs.add(g.getString(j)) }
            playlists.add(Playlist(x.getString("id"), x.getString("name"), x.optString("link"), gs, x.optInt("color", 0), x.optString("icon", "headphones"),
                if (x.isNull("coverPath")) null else x.optString("coverPath"))) } }
        scenes.clear(); o.optJSONArray("scenes")?.let { a -> for (i in 0 until a.length()) { val x = a.getJSONObject(i)
            val s = Scene(x.getString("id"), x.getString("name"), x.optString("icon", "home"), x.optBoolean("enabled", true))
            x.optJSONArray("wifi")?.let { w -> for (j in 0 until w.length()) s.wifi.add(w.getString(j)) }
            s.device = if (x.isNull("device")) null else x.optString("device")
            x.optJSONArray("devices")?.let { d -> for (j in 0 until d.length()) d.optString(j).takeIf { it.isNotBlank() }?.let { s.devices.add(it) } }
            if (s.devices.isEmpty() && !s.device.isNullOrBlank()) s.devices.add(s.device!!)
            s.device = s.devices.firstOrNull()
            s.noBt = x.optString("noBt", "notify"); s.whilePlaying = x.optString("whilePlaying", "after"); s.leaveMin = x.optInt("leaveMin", 3)
            s.autoVolume = x.optBoolean("autoVolume", false); s.volumePct = x.optInt("volumePct", 40).coerceIn(0, 100)
            x.optJSONArray("slots")?.let { sa -> for (j in 0 until sa.length()) { val y = sa.getJSONObject(j)
                val daySet = mutableSetOf<Int>()
                y.optJSONArray("days")?.let { d -> for (k in 0 until d.length()) daySet.add(d.getInt(k)) }
                val sl = Slot(
                    y.optBoolean("allDay", true),
                    y.optInt("startMin", -1),
                    y.optInt("endMin", -1),
                    daySet,
                    if (y.isNull("playlistId")) null else y.optString("playlistId"),
                )
                s.slots.add(sl) } }
            scenes.add(s) } }
    }

    private fun load() {
        if (file.exists()) {
            try {
                fromJson(JSONObject(file.readText()))
                if (pendingSave) save()
            } catch (e: Exception) { seeded = false }
        } else {
            seeded = false
            save()
        }
        if (dropSeededDemo()) save()
        if (cleanLyricRows()) save()
        if (accounts.isEmpty()) { accounts["B站"] = false; accounts["YouTube"] = false }
    }

    @Synchronized
    fun save() {
        try {
            val text = toJson().toString()
            val tmp = File(ctx.filesDir, "mollymusic.json.tmp")
            tmp.writeText(text)
            if (!tmp.renameTo(file)) file.writeText(text)
        } catch (_: Exception) {}
    }

    fun reload() { load(); version++ }

    // ---------- 0.1.7 helpers ----------
    fun songKey(title: String, artist: String) = title.trim().lowercase() + "\u0001" + artist.trim().lowercase()

    fun rawGenres(p: Play): List<String> =
        p.genres.ifEmpty { splitGenreTags(p.genre) }.ifEmpty { listOf("Unknown") }

    /** Big label shown on the records page for a raw genre. */
    fun displayGenre(raw: String): String {
        val g = raw.ifBlank { "Unknown" }
        genreGroups.firstOrNull { grp -> grp.members.any { it.equals(g, true) } }?.let { return it.name }
        return g
    }

    fun displayGenres(p: Play): List<String> = rawGenres(p).map { displayGenre(it) }.distinct()

    fun deletePlay(id: Long) { if (plays.removeAll { it.id == id }) changed() }

    fun deleteDay(day: LocalDate) {
        if (plays.removeAll { dayOf(it.startMs) == day }) changed()
    }

    fun hiddenAppRecordCount(): Int {
        val hidden = apps.filter { !it.included }.map { it.pkg }.toSet()
        return plays.count { it.app in hidden }
    }

    fun deleteHiddenAppRecords(): Int {
        val hidden = apps.filter { !it.included }.map { it.pkg }.toSet()
        val before = plays.size
        plays.removeAll { it.app in hidden }
        if (plays.size != before) changed()
        return before - plays.size
    }

    fun skippedRecordCount(): Int = plays.count { it.listenedSec < skipSec }

    fun deleteSkippedRecords(): Int {
        val before = plays.size
        plays.removeAll { it.listenedSec < skipSec }
        if (plays.size != before) changed()
        return before - plays.size
    }

    /** Manual genres. [wholeSong] also remembers the whole selection for later plays of the song. */
    fun setManualGenres(id: Long, selectedGenres: List<String>, wholeSong: Boolean) {
        val tags = selectedGenres.flatMap { splitGenreTags(it) }
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()
        val i = plays.indexOfFirst { it.id == id }
        if (i < 0 || tags.isEmpty()) return
        val joined = tags.joinToString(" · ")
        val p = plays[i]
        plays[i] = p.copy(
            genre = joined,
            genres = tags,
            genreSource = "manual",
            genreConfidence = 100
        )
        if (wholeSong) {
            val key = songKey(p.title, p.artist)
            songGenres[key] = joined
            for (j in plays.indices) {
                val q = plays[j]
                if (songKey(q.title, q.artist) == key) {
                    plays[j] = q.copy(
                        genre = joined,
                        genres = tags,
                        genreSource = "manual",
                        genreConfidence = 100
                    )
                }
            }
        }
        tags.forEach { if (it !in genres) genres.add(it) }
        changed()
    }

    fun movePlaylist(fromId: String, toId: String) {
        val from = playlists.indexOfFirst { it.id == fromId }
        val to = playlists.indexOfFirst { it.id == toId }
        if (from < 0 || to < 0 || from == to) return
        val item = playlists.removeAt(from)
        playlists.add(to, item)
        changed()
    }

    fun moveScene(fromId: String, toId: String) {
        val from = scenes.indexOfFirst { it.id == fromId }
        val to = scenes.indexOfFirst { it.id == toId }
        if (from < 0 || to < 0 || from == to) return
        val item = scenes.removeAt(from)
        scenes.add(to, item)
        changed()
    }

    /** Playlist tag tabs, in [genres] order, then any tag only used by a playlist. */
    fun playlistTags(): List<String> {
        val used = playlists.flatMap { it.genres }.distinct()
        return (genres.filter { it in used } + used.filter { it !in genres }).distinct()
    }

    // ---------- queries ----------
    /** Any mute rule is switched on: the all-day card or at least one place. */
    fun muteWatching(): Boolean = muteEnabled || mutePlaces.any { it.enabled }

    fun appIncluded(pkg: String) = apps.firstOrNull { it.pkg == pkg }?.included ?: true

    fun visiblePlays(): List<Play> = plays.filter { appIncluded(it.app) && (showSkipped || it.listenedSec >= skipSec) }

    fun playsOn(day: LocalDate): List<Play> = visiblePlays().filter { dayOf(it.startMs) == day }.sortedByDescending { it.startMs }

    fun isSkipped(p: Play) = p.listenedSec < skipSec

    fun playlist(id: String?) = playlists.firstOrNull { it.id == id }

    fun newId() = java.util.UUID.randomUUID().toString().take(8)

    fun addRecent(q: String) {
        val t = q.trim(); if (t.isEmpty()) return
        recentSearches.remove(t); recentSearches.add(0, t)
        while (recentSearches.size > 8) recentSearches.removeAt(recentSearches.size - 1)
        changed()
    }

    // called from the notification listener (background thread)
    @Synchronized
    fun recordPlay(p: Play) {
        val manual = songGenres[songKey(p.title, p.artist)]
        plays.add(if (manual != null) {
            val tags = splitGenreTags(manual)
            p.copy(
                genre = tags.joinToString(" · "),
                genres = tags,
                genreSource = "manual",
                genreConfidence = 100
            )
        } else p)
        if (apps.none { it.pkg == p.app }) apps.add(AppEntry(p.app, p.appLabel, true))
        changed()
    }

    @Synchronized
    fun updatePlayDuration(id: Long, sec: Int) {
        val i = plays.indexOfFirst { it.id == id }
        if (i >= 0) { plays[i] = plays[i].copy(listenedSec = sec); changed() }
    }

    @Synchronized
    fun updatePlayInfo(id: Long, title: String, artist: String) {
        val i = plays.indexOfFirst { it.id == id }
        if (i >= 0) { plays[i] = plays[i].copy(title = title, artist = artist); changed() }
    }

    @Synchronized
    fun updatePlayMediaId(id: Long, mediaId: String?) {
        val value = mediaId?.trim()?.takeIf { it.isNotEmpty() } ?: return
        val i = plays.indexOfFirst { it.id == id }
        if (i >= 0 && plays[i].mediaId.isNullOrBlank()) {
            plays[i] = plays[i].copy(mediaId = value)
            changed()
        }
    }

    @Synchronized
    fun updatePlayGenre(
        id: Long,
        genre: String,
        source: String = "",
        confidence: Int = 0,
        genres: List<String> = splitGenreTags(genre),
        mediaId: String? = null,
    ) {
        val i = plays.indexOfFirst { it.id == id }
        if (i < 0) return
        var updated = plays[i]
        val discoveredId = mediaId?.trim()?.takeIf { it.isNotEmpty() }
        if (discoveredId != null && updated.mediaId.isNullOrBlank()) updated = updated.copy(mediaId = discoveredId)
        if (genre.isNotBlank() && updated.genreSource != "manual") {
            updated = updated.copy(genre = genre, genres = genres, genreSource = source, genreConfidence = confidence)
        }
        if (updated != plays[i]) {
            plays[i] = updated
            changed()
        }
    }

    @Synchronized
    fun updatePlayArt(id: Long, artPath: String) {
        val i = plays.indexOfFirst { it.id == id }
        if (i >= 0 && artPath.isNotBlank() && plays[i].artPath.isNullOrBlank()) {
            plays[i] = plays[i].copy(artPath = artPath)
            changed()
        }
    }

    fun noteApp(pkg: String, label: String) {
        if (apps.none { it.pkg == pkg }) { apps.add(AppEntry(pkg, label, true)); changed() }
    }

    // ---------- remove demo content written by 0.1.0 seed() ----------
    // 0.1.0 filled a fresh install with mockup demo data. Plays carry sample=true; the other demo
    // items are recognised by their fixed seed ids / exact seed content. Anything the user made
    // herself (random ids, real captured plays) is kept.
    private fun dropSeededDemo(): Boolean {
        var changedAny = false
        val before = plays.size
        plays.removeAll { it.sample }
        if (plays.size != before) changedAny = true
        if (seeded) {
            val demoPlaylists = mapOf(
                "night" to "夜晚放鬆", "work" to "深度工作", "run" to "有氧", "morning" to "起床不必急",
            )
            if (playlists.removeAll { demoPlaylists[it.id] == it.name }) changedAny = true
            val demoScenes = mapOf("home" to "回家", "phones" to "耳機", "office" to "進公司")
            if (scenes.removeAll { demoScenes[it.id] == it.name }) changedAny = true
            if (mutePlaces.removeAll { it.name == "公司" && it.networks() == listOf("Office-HK") }) changedAny = true
            val realApps = plays.map { it.app }.toSet()
            val demoApps = setOf("tv.danmaku.bili", "com.google.android.youtube", "com.anthropic.claude", "com.android.chrome")
            if (apps.removeAll { it.pkg in demoApps && it.pkg !in realApps }) changedAny = true
            if (recentSearches.removeAll { it == "鹿晗" || it == "Hip-Hop" }) changedAny = true
            val usedGenres = playlists.flatMap { it.genres }.toSet() + plays.map { it.genre }.toSet()
            val demoGenres = setOf("R&B", "華語", "Electronic", "Hip-Hop", "華語流行")
            if (genres.removeAll { it in demoGenres && it !in usedGenres }) changedAny = true
            seeded = false
            changedAny = true
        }
        return changedAny
    }


    // ---------- 0.1.2: repair records captured from lyric / credit lines ----------
    // Players that show lyrics in the media notification produced rows whose title is a lyric line
    // or 「作词: …」, with 「Song - Artist」 in the artist line, plus duplicate and 0:00 rows whenever
    // the lyric changed. Only rows that can be identified safely are touched:
    //  - lyric rows are recognised because the artist line is "X - Y" while the title is not X;
    //  - credit rows that cannot be matched to a song are left as they are;
    //  - duplicates are merged only when the same song from the same app repeats within 3 minutes
    //    and the group contains a lyric row or a 0-second row. Listened time is summed, because each
    //    fragment only counted the time until the next notification change.
    private fun cleanLyricRows(): Boolean {
        var changedAny = false
        val lyricIds = HashSet<Long>()
        val TI = io.molly.music.capture.TrackIdentity
        for (i in plays.indices) {
            val p = plays[i]
            val split = TI.splitSongArtist(p.artist) ?: continue
            if (TI.norm(split.first) == TI.norm(p.title)) continue
            plays[i] = p.copy(title = split.first, artist = split.second)
            lyricIds.add(p.id)
            changedAny = true
        }
        val order = plays.indices.sortedBy { plays[it].startMs }
        val lastOfApp = HashMap<String, Int>()
        val remove = HashSet<Long>()
        val merged = HashMap<Int, Play>()
        for (idx in order) {
            val p = merged[idx] ?: plays[idx]
            val prevIdx = lastOfApp[p.app]
            if (prevIdx != null) {
                val prev = merged[prevIdx] ?: plays[prevIdx]
                val lyricInvolved = p.id in lyricIds || prev.id in lyricIds
                // Lyric fragments of one song can be spread over the song's length; plain 0-second duplicates only within 3 minutes.
                val close = p.startMs - prev.startMs <= (if (lyricInvolved) 900_000L else 180_000L)
                val same = TI.sameSong(prev.title, prev.artist, p.title, p.artist)
                val suspect = lyricInvolved || p.listenedSec == 0 || prev.listenedSec == 0
                if (close && same && suspect) {
                    val prevBadGenre = prev.genre.isBlank() || prev.genre == "Unknown" || prev.id in lyricIds
                    val pGoodGenre = p.genre.isNotBlank() && p.genre != "Unknown" && p.id !in lyricIds
                    val genreFrom = if (prevBadGenre && pGoodGenre) p else prev
                    merged[prevIdx] = prev.copy(
                        artist = prev.artist.ifBlank { p.artist },
                        listenedSec = prev.listenedSec + p.listenedSec,
                        genre = genreFrom.genre.ifBlank { "Unknown" },
                        genres = rawGenres(genreFrom),
                        genreSource = genreFrom.genreSource,
                        genreConfidence = genreFrom.genreConfidence,
                    )
                    remove.add(p.id)
                    changedAny = true
                    continue
                }
            }
            lastOfApp[p.app] = idx
        }
        for ((i, m) in merged) plays[i] = m
        if (remove.isNotEmpty()) plays.removeAll { it.id in remove }
        return changedAny
    }

    companion object {
        fun dayOf(ms: Long): LocalDate = java.time.Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDate()
    }
}
