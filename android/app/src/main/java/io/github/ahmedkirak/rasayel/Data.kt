package io.github.ahmedkirak.rasayel

import android.content.Context
import io.github.ahmedkirak.rasayel.core.Arabic
import io.github.ahmedkirak.rasayel.core.Catalog
import io.github.ahmedkirak.rasayel.core.CatalogEntry
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.ScheduleSettings
import io.github.ahmedkirak.rasayel.core.UserState
import io.github.ahmedkirak.rasayel.core.VerseRef
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.LocalDateTime

data class Surah(val n: Int, val name: String, val ayat: Int)

/** Read-only Quran text (Tanzil) + surah names, loaded once from assets. */
class Quran private constructor(
    private val ayat: Map<Long, String>,
    val surahs: List<Surah>,
) {
    private val normalized by lazy { ayat.mapValues { Arabic.normalize(it.value) } }

    fun ayah(s: Int, a: Int): String = ayat[key(s, a)] ?: ""
    fun words(s: Int, a: Int): List<String> = ayah(s, a).split(" ")

    fun text(ref: VerseRef): String = when {
        ref.isPartial -> words(ref.surah, ref.start).subList(ref.wordFrom!! - 1, ref.wordTo!!).joinToString(" ")
        ref.end == ref.start -> ayah(ref.surah, ref.start)
        else -> (ref.start..ref.end).joinToString(" ") { "${ayah(ref.surah, it)} ﴿$it﴾" }
    }

    fun label(ref: VerseRef): String {
        val nums = if (ref.end == ref.start) "${ref.start}" else "${ref.start}–${ref.end}"
        return "${surahs[ref.surah - 1].name} · $nums"
    }

    fun search(q: String, limit: Int = 50): List<Pair<Int, Int>> {
        val n = Arabic.normalize(q)
        if (n.length < 2) return emptyList()
        return normalized.entries.asSequence()
            .filter { n in it.value }
            .map { (it.key shr 16).toInt() to (it.key and 0xFFFF).toInt() }
            .sortedWith(compareBy({ it.first }, { it.second }))
            .take(limit).toList()
    }

    companion object {
        private fun key(s: Int, a: Int) = (s.toLong() shl 16) or a.toLong()

        @Volatile private var instance: Quran? = null

        fun get(ctx: Context): Quran = instance ?: synchronized(this) {
            instance ?: load(ctx).also { instance = it }
        }

        private fun load(ctx: Context): Quran {
            val map = HashMap<Long, String>(6300)
            ctx.assets.open("quran-simple.txt").bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    if (line.isBlank() || line.startsWith("#")) return@forEach
                    val p = line.split("|", limit = 3)
                    map[key(p[0].toInt(), p[1].toInt())] = p[2].trim()
                }
            }
            val arr = JSONArray(ctx.assets.open("surahs.json").bufferedReader().readText())
            val surahs = (0 until arr.length()).map {
                val o = arr.getJSONObject(it)
                Surah(o.getInt("n"), o.getString("name"), o.getInt("ayat"))
            }
            return Quran(map, surahs)
        }
    }
}

fun loadCatalog(ctx: Context): Catalog {
    val o = JSONObject(ctx.assets.open("verses.json").bufferedReader().readText())
    val arr = o.getJSONArray("verses")
    return Catalog(
        o.getInt("catalog_version"),
        (0 until arr.length()).map { arr.getJSONObject(it).let { v -> CatalogEntry(v.getString("id"), v.getInt("added_in")) } },
    )
}

/** Everything the app remembers, in one small JSON file. */
data class AppState(
    val user: UserState = UserState(),
    var settings: ScheduleSettings = ScheduleSettings(),
    val bag: MutableList<String> = mutableListOf(),
    var lastFire: LocalDateTime? = null,
    var lastVerse: String? = null,
    var display: String = "notification", // notification | popup
    var theme: String = "system",         // system | light | dark
    var popupFallback: Boolean = true,
    var popupSeconds: Int = 10,
    var active: Boolean = true,           // master on/off for all messages           // how long the pop-up stays (2..20)    // pop-up can't show (locked/off): send a notification instead?
    val log: MutableList<String> = mutableListOf(),
)

class Store(private val ctx: Context) {
    private val file get() = File(ctx.filesDir, "state.json")
    val catalog: Catalog by lazy { loadCatalog(ctx) }

    @Synchronized
    fun load(): AppState {
        if (!file.exists()) {
            // First run: everything shipped counts as already seen, no "new verses" banner.
            val st = AppState()
            Merge.markSeen(catalog, st.user)
            save(st)
            return st
        }
        val o = JSONObject(file.readText())
        val u = o.optJSONObject("user") ?: JSONObject()
        val s = o.optJSONObject("settings") ?: JSONObject()
        val d = ScheduleSettings()
        return AppState(
            user = UserState(
                u.optInt("seen_catalog_version", 0),
                u.optJSONArray("disabled_defaults").strings().toMutableList(),
                u.optJSONArray("custom").strings().toMutableList(),
            ),
            settings = ScheduleSettings(
                mode = s.optString("mode", d.mode),
                intervalMinutes = s.optInt("interval_minutes", d.intervalMinutes),
                quietEnabled = s.optBoolean("quiet_enabled", d.quietEnabled),
                quietStart = s.optString("quiet_start", d.quietStart),
                quietEnd = s.optString("quiet_end", d.quietEnd),
                fixedTimes = s.optJSONArray("fixed_times")?.strings() ?: d.fixedTimes,
                randomStart = s.optString("random_start", d.randomStart),
                randomEnd = s.optString("random_end", d.randomEnd),
                randomCount = s.optInt("random_count", d.randomCount),
                randomMinGap = s.optInt("random_min_gap", d.randomMinGap),
            ),
            bag = o.optJSONArray("bag").strings().toMutableList(),
            lastFire = o.optString("last_fire", "").takeIf { it.isNotEmpty() }?.let(LocalDateTime::parse),
            lastVerse = o.optString("last_verse", "").takeIf { it.isNotEmpty() },
            display = s.optString("display", "notification"),
            theme = s.optString("theme", "system"),
            popupFallback = s.optBoolean("popup_fallback", true),
            popupSeconds = s.optInt("popup_seconds", 10).coerceIn(2, 20),
            active = s.optBoolean("active", true),
            log = o.optJSONArray("log").strings().toMutableList(),
        )
    }

    @Synchronized
    fun save(st: AppState) {
        val s = st.settings
        val o = JSONObject()
            .put("user", JSONObject()
                .put("seen_catalog_version", st.user.seenCatalogVersion)
                .put("disabled_defaults", JSONArray(st.user.disabledDefaults))
                .put("custom", JSONArray(st.user.custom)))
            .put("settings", JSONObject()
                .put("mode", s.mode)
                .put("interval_minutes", s.intervalMinutes)
                .put("quiet_enabled", s.quietEnabled)
                .put("quiet_start", s.quietStart)
                .put("quiet_end", s.quietEnd)
                .put("fixed_times", JSONArray(s.fixedTimes))
                .put("random_start", s.randomStart)
                .put("random_end", s.randomEnd)
                .put("random_count", s.randomCount)
                .put("random_min_gap", s.randomMinGap)
                .put("display", st.display)
                .put("theme", st.theme)
                .put("popup_fallback", st.popupFallback)
                .put("popup_seconds", st.popupSeconds)
                .put("active", st.active))
            .put("bag", JSONArray(st.bag))
            .put("last_fire", st.lastFire?.toString() ?: "")
            .put("last_verse", st.lastVerse ?: "")
            .put("log", JSONArray(st.log))
        val tmp = File(ctx.filesDir, "state.json.tmp")
        tmp.writeText(o.toString(1))
        tmp.renameTo(file)
    }

    /**
     * Save from the screen: the UI owns the user's choices and settings, but the alarm
     * owns last-fire / bag / log, which may have changed on disk while the app was open.
     */
    @Synchronized
    fun saveFromUi(st: AppState) {
        if (file.exists()) {
            val disk = load()
            st.lastFire = disk.lastFire
            st.lastVerse = disk.lastVerse
            st.bag.clear(); st.bag.addAll(disk.bag)
            st.log.clear(); st.log.addAll(disk.log)
        }
        save(st)
    }

    /** Next verse from a shuffle bag: every active verse once before any repeats. */
    @Synchronized
    fun pickNext(st: AppState): String? {
        val active = Merge.active(catalog, st.user)
        if (active.isEmpty()) return null
        st.bag.retainAll(active.toSet())
        if (st.bag.isEmpty()) {
            st.bag.addAll(active.shuffled())
            if (st.bag.size > 1 && st.bag.first() == st.lastVerse) st.bag.add(st.bag.removeAt(0))
        }
        return st.bag.removeAt(0).also { st.lastVerse = it }
    }
}

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }
