package io.github.ahmedkirak.rasayel

import android.content.Context
import io.github.ahmedkirak.rasayel.core.Arabic
import io.github.ahmedkirak.rasayel.core.Bag
import io.github.ahmedkirak.rasayel.core.Catalog
import io.github.ahmedkirak.rasayel.core.CatalogEntry
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.QuranText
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

    /** The verse as the app shows it (no rub el hizb sign, see [QuranText.display]). */
    fun text(ref: VerseRef): String = when {
        ref.isPartial -> QuranText.display(words(ref.surah, ref.start).subList(ref.wordFrom!! - 1, ref.wordTo!!).joinToString(" "))
        ref.end == ref.start -> QuranText.display(ayah(ref.surah, ref.start))
        else -> (ref.start..ref.end).joinToString(" ") { "${QuranText.display(ayah(ref.surah, it))} ﴿$it﴾" }
    }

    fun label(ref: VerseRef): String {
        val nums = if (ref.end == ref.start) "${ref.start}" else "${ref.start}–${ref.end}"
        return "${surahs[ref.surah - 1].name} · $nums"
    }

    /** Same rule as the Python app: the id points at real ayat (and real words) of the Tanzil text. */
    fun isValid(ref: VerseRef): Boolean {
        if (ref.surah !in 1..surahs.size) return false
        val n = surahs[ref.surah - 1].ayat
        if (!(1 <= ref.start && ref.start <= ref.end && ref.end <= n)) return false
        if (ref.isPartial) return ref.wordTo!! <= words(ref.surah, ref.start).size
        return true
    }

    fun isValid(id: String): Boolean = runCatching { isValid(VerseRef.parse(id)) }.getOrDefault(false)

    /** Search reads a normalized copy of all 6236 ayat; build it ahead, off the main thread. */
    fun warmSearch() { normalized.size }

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
                    val s = p[0].toInt()
                    val a = p[1].toInt()
                    map[key(s, a)] = QuranText.stripBasmala(s, a, p[2].trim())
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
    var active: Boolean = true,           // master on/off for all messages
    val log: MutableList<String> = mutableListOf(),
    var pendingPopup: String? = null,     // a pop-up missed because the phone was locked, still being retried
    var pendingUntil: LocalDateTime? = null,
    var textVersion: Int = QuranText.TEXT_VERSION, // word numbering of saved ids (see QuranText)
    var announcedCatalogVersion: Int = 0,  // last catalog whose new verses got a notification
    val loved: MutableList<String> = mutableListOf(), // «دي لمستني»: shown more often (see Bag)
    var snoozeUntil: LocalDateTime? = null, // «ذكّرني بعد ساعة»: no messages before this (see Snooze)
) {
    companion object {
        /**
         * A new install (or a broken state.json started over). These differ from the field defaults
         * above, which are what an older file with a missing key means: a verse every 5 minutes as a
         * pop-up, no quiet hours, nothing while the phone is locked, theme follows the system.
         * Existing users keep whatever their file says.
         */
        fun newInstall(catalogVersion: Int) = AppState(
            settings = ScheduleSettings(intervalMinutes = 5, quietEnabled = false),
            display = "popup",
            popupFallback = false,
            theme = "system",
            announcedCatalogVersion = catalogVersion,
        )
    }
}

/**
 * One lock for state.json in the whole process. The screen and the alarm receivers each make
 * their own Store, so a per-instance lock would not stop them overwriting each other.
 */
object StateLock

class Store(private val ctx: Context) {
    private val file get() = File(ctx.filesDir, "state.json")
    val catalog: Catalog by lazy { loadCatalog(ctx) }

    fun load(): AppState = synchronized(StateLock) {
        if (!file.exists()) return fresh()
        try {
            parse(file.readText())
        } catch (e: Exception) {
            // A broken file must not stop the app or the alarms: keep it aside and start over.
            android.util.Log.e("Rasayel", "state.json unreadable, starting fresh", e)
            runCatching { file.copyTo(File(ctx.filesDir, "state.json.bad"), overwrite = true) }
            file.delete()
            fresh()
        }
    }

    /** First run: everything shipped counts as already seen, no "new verses" banner. */
    private fun fresh(): AppState {
        val st = AppState.newInstall(catalog.version)
        Merge.markSeen(catalog, st.user)
        save(st)
        return st
    }

    /** Read, change, write, all under the one lock, so nobody's change is lost in between. */
    fun update(block: (AppState) -> Unit): AppState = synchronized(StateLock) {
        val st = load()
        block(st)
        save(st)
        st
    }

    private fun parse(text: String): AppState {
        val o = JSONObject(text)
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
            pendingPopup = o.optString("pending_popup", "").takeIf { it.isNotEmpty() },
            pendingUntil = o.optString("pending_until", "").takeIf { it.isNotEmpty() }?.let(LocalDateTime::parse),
            textVersion = o.optInt("text_version", 1),
            announcedCatalogVersion = o.optInt("announced_catalog_version", 0),
            loved = o.optJSONArray("loved").strings().toMutableList(),
            snoozeUntil = o.optString("snooze_until", "").takeIf { it.isNotEmpty() }?.let(LocalDateTime::parse),
        ).also { if (it.textVersion < QuranText.TEXT_VERSION) migrateText(it) }
    }

    /** Saved word ids from before the basmala was dropped from ayah 1 counted it as 4 words. */
    private fun migrateText(st: AppState) {
        val custom = st.user.custom.mapNotNull { QuranText.migrateId(it) }.distinct()
        st.user.custom.apply { clear(); addAll(custom) }
        val bag = st.bag.mapNotNull { QuranText.migrateId(it) }
        st.bag.apply { clear(); addAll(bag) }
        st.lastVerse = st.lastVerse?.let { QuranText.migrateId(it) }
        st.pendingPopup = st.pendingPopup?.let { QuranText.migrateId(it) }
        if (st.pendingPopup == null) st.pendingUntil = null
        st.textVersion = QuranText.TEXT_VERSION
    }

    fun save(st: AppState): Unit = synchronized(StateLock) {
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
            .put("pending_popup", st.pendingPopup ?: "")
            .put("pending_until", st.pendingUntil?.toString() ?: "")
            .put("text_version", st.textVersion)
            .put("announced_catalog_version", st.announcedCatalogVersion)
            .put("loved", JSONArray(st.loved))
            .put("snooze_until", st.snoozeUntil?.toString() ?: "")
        val tmp = File(ctx.filesDir, "state.json.tmp")
        tmp.writeText(o.toString(1))
        if (!tmp.renameTo(file)) { // shouldn't happen on Android; don't lose the write if it does
            file.writeText(tmp.readText())
            tmp.delete()
        }
    }

    /**
     * Save from the screen: the UI owns the user's choices and settings, but the alarm
     * owns last-fire / bag / log, which may have changed on disk while the app was open.
     * Those are taken from disk (into [st] too, so the screen shows them).
     */
    fun saveFromUi(st: AppState) {
        update { disk ->
            st.lastFire = disk.lastFire
            st.lastVerse = disk.lastVerse
            st.bag.clear(); st.bag.addAll(disk.bag)
            st.log.clear(); st.log.addAll(disk.log)
            st.pendingPopup = disk.pendingPopup
            st.pendingUntil = disk.pendingUntil
            st.announcedCatalogVersion = disk.announcedCatalogVersion
            st.snoozeUntil = disk.snoozeUntil // set from a message's button; the screen ends it with its own update
            st.loved.clear(); st.loved.addAll(disk.loved) // the card has a heart too: changed only by setLoved
            disk.user.seenCatalogVersion = st.user.seenCatalogVersion
            disk.user.disabledDefaults.apply { clear(); addAll(st.user.disabledDefaults) }
            disk.user.custom.apply { clear(); addAll(st.user.custom) }
            disk.settings = st.settings
            disk.display = st.display
            disk.theme = st.theme
            disk.popupFallback = st.popupFallback
            disk.popupSeconds = st.popupSeconds
            disk.active = st.active
        }
    }

    /** «دي لمستني» on or off, from the screen or the card. The round already running follows right away. */
    fun setLoved(id: String, on: Boolean): AppState = update { st ->
        if (on == (id in st.loved)) return@update
        if (on) {
            st.loved.add(id)
            Bag.love(st.bag, id, st.lastVerse)
        } else {
            st.loved.remove(id)
            Bag.unlove(st.bag, id)
        }
    }

    /** Active verses whose ids point at real text: one bad id must not break delivery. */
    fun active(st: AppState): List<String> {
        val q = Quran.get(ctx)
        return Merge.active(catalog, st.user).filter { q.isValid(it) }
    }

    /** The verse to show where there's room for one (home screen card, widget): the last one that came, or the first. */
    fun current(st: AppState): String? = active(st).let { ids -> st.lastVerse?.takeIf { it in ids } ?: ids.firstOrNull() }

    /** Next verse from a shuffle bag: every active verse once a round, loved ones more often. */
    fun pickNext(st: AppState): String? {
        val active = active(st)
        if (active.isEmpty()) return null
        st.bag.retainAll(active.toSet())
        if (st.bag.isEmpty()) {
            st.bag.addAll(Bag.fill(active, st.loved.toSet(), st.lastVerse))
        }
        return st.bag.removeAt(0).also { st.lastVerse = it }
    }
}

private fun JSONArray?.strings(): List<String> =
    if (this == null) emptyList() else (0 until length()).map { getString(it) }
