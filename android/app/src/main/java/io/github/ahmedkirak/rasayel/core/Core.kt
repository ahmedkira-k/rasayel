package io.github.ahmedkirak.rasayel.core

// Pure logic, no Android imports: ported line for line from windows/rasayel/core
// and checked against the same vectors in data/*_tests.json.

import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.random.Random

// ---------------------------------------------------------------- verse ids

/** "94:6", "65:2-3" (run of ayat), "2:286#1-9" (words 1..9 of one ayah). */
data class VerseRef(
    val surah: Int,
    val start: Int,
    val end: Int,
    val wordFrom: Int? = null,
    val wordTo: Int? = null,
) {
    val isPartial get() = wordFrom != null

    fun toId(): String = when {
        isPartial -> "$surah:$start#$wordFrom-$wordTo"
        end != start -> "$surah:$start-$end"
        else -> "$surah:$start"
    }

    companion object {
        private val RX = Regex("""^([0-9]{1,3}):([0-9]{1,3})(?:-([0-9]{1,3})|#([0-9]{1,3})-([0-9]{1,3}))?$""") // ASCII digits only

        fun parse(id: String): VerseRef {
            val m = RX.matchEntire(id.trim()) ?: throw IllegalArgumentException("bad verse id: $id")
            val g = m.groupValues
            val s = g[1].toInt()
            val a = g[2].toInt()
            if (g[3].isNotEmpty()) {
                val e = g[3].toInt()
                require(e > a) { "bad range in $id" }
                return VerseRef(s, a, e)
            }
            if (g[4].isNotEmpty()) {
                val wf = g[4].toInt()
                val wt = g[5].toInt()
                require(wf >= 1 && wt >= wf) { "bad word range in $id" }
                return VerseRef(s, a, a, wf, wt)
            }
            return VerseRef(s, a, a)
        }
    }
}

// ---------------------------------------------------------------- catalog merge

data class CatalogEntry(val id: String, val addedIn: Int)
data class Catalog(val version: Int, val verses: List<CatalogEntry>) {
    val defaultIds get() = verses.map { it.id }
}

data class UserState(
    var seenCatalogVersion: Int = 0,
    val disabledDefaults: MutableList<String> = mutableListOf(),
    val custom: MutableList<String> = mutableListOf(),
)

object Merge {
    /** Defaults in catalog order (minus disabled), then the user's own, no duplicates. */
    fun active(cat: Catalog, st: UserState): List<String> {
        val disabled = st.disabledDefaults.toSet()
        val seen = HashSet<String>()
        return (cat.defaultIds + st.custom).filter { it !in disabled && seen.add(it) }
    }

    /** Defaults added after the version the user last saw, and not disabled. */
    fun new(cat: Catalog, st: UserState): List<String> =
        cat.verses.filter { it.addedIn > st.seenCatalogVersion && it.id !in st.disabledDefaults }.map { it.id }

    fun remove(cat: Catalog, st: UserState, id: String) {
        st.custom.remove(id)
        if (id in cat.defaultIds && id !in st.disabledDefaults) st.disabledDefaults.add(id)
    }

    fun add(cat: Catalog, st: UserState, id: String) {
        if (st.disabledDefaults.remove(id)) return
        if (id in cat.defaultIds || id in st.custom) return
        st.custom.add(id)
    }

    fun restoreDefaults(st: UserState) = st.disabledDefaults.clear()

    fun markSeen(cat: Catalog, st: UserState) {
        st.seenCatalogVersion = cat.version
    }
}

// ---------------------------------------------------------------- schedule

/** Tiny PRNG, 32-bit output, identical to the Python one. */
class Mulberry32(seed: Int) {
    private var a = seed

    fun nextU32(): Long {
        a += 0x6D2B79F5
        var t = a
        t = (t xor (t ushr 15)) * (t or 1)
        t = t xor (t + (t xor (t ushr 7)) * (t or 61))
        return (t xor (t ushr 14)).toLong() and 0xFFFFFFFFL
    }
}

data class ScheduleSettings(
    val mode: String = "interval", // interval | fixed | random
    val intervalMinutes: Int = 120,
    val quietEnabled: Boolean = true,
    val quietStart: String = "23:00",
    val quietEnd: String = "07:00",
    val fixedTimes: List<String> = listOf("09:00", "15:00", "21:00"),
    val randomStart: String = "09:00",
    val randomEnd: String = "21:00",
    val randomCount: Int = 3,
    val randomMinGap: Int = 45,
)

object Schedule {
    fun hm(s: String): Int = s.split(":").let { it[0].toInt() * 60 + it[1].toInt() }

    private fun at(d: LocalDate, minutes: Int): LocalDateTime =
        d.atStartOfDay().plusMinutes(minutes.toLong())

    fun windowMinutes(start: String, end: String): Int {
        val s = hm(start)
        val e = hm(end)
        return if (e > s) e - s else e + 24 * 60 - s
    }

    /** At most one message per quarter hour of the window (10:00-11:00 -> 4). */
    fun maxRandomCount(start: String, end: String): Int = maxOf(1, windowMinutes(start, end) / 15)

    fun randomTimes(d: LocalDate, start: String, end: String, count: Int, minGap: Int): List<Int> {
        val s = hm(start)
        var e = hm(end)
        if (e <= s) e += 24 * 60
        val n = maxOf(1, minOf(count, maxRandomCount(start, end)))
        val seg = (e - s) / n
        val gap = minOf(minGap, seg / 2) // many times in a short window: shrink the gap, keep some randomness
        val rng = Mulberry32(d.year * 10000 + d.monthValue * 100 + d.dayOfMonth)
        return (0 until n).map { i ->
            val room = seg - gap
            val off = if (room > 0) (rng.nextU32() % room).toInt() else 0
            s + i * seg + off
        }
    }

    private fun inQuiet(t: LocalDateTime, qs: Int, qe: Int): Boolean {
        val m = t.hour * 60 + t.minute
        if (qs == qe) return false
        return if (qs < qe) m in qs until qe else (m >= qs || m < qe)
    }

    private fun quietEndAfter(t: LocalDateTime, qe: Int): LocalDateTime {
        val c = at(t.toLocalDate(), qe)
        return if (c.isAfter(t)) c else c.plusDays(1)
    }

    fun nextFire(nowIn: LocalDateTime, s: ScheduleSettings, lastFire: LocalDateTime?): LocalDateTime {
        val now = nowIn.withSecond(0).withNano(0)
        when (s.mode) {
            "fixed" -> {
                val times = s.fixedTimes.map { hm(it) }.sorted()
                for (day in 0L..1L) {
                    val d = now.toLocalDate().plusDays(day)
                    for (m in times) at(d, m).let { if (it.isAfter(now)) return it }
                }
                error("unreachable")
            }
            "random" -> {
                for (day in -1L..2L) {
                    val d = now.toLocalDate().plusDays(day)
                    for (m in randomTimes(d, s.randomStart, s.randomEnd, s.randomCount, s.randomMinGap)) {
                        at(d, m).let { if (it.isAfter(now)) return it }
                    }
                }
                error("unreachable")
            }
        }
        val step = maxOf(1, s.intervalMinutes).toLong()
        var t = if (lastFire == null) now.plusMinutes(step) else {
            var lf = lastFire.withSecond(0).withNano(0)
            if (lf.isAfter(now)) lf = now // clock was moved back: count from now, not from "the future"
            val c = lf.plusMinutes(step)
            if (!c.isAfter(now)) now.plusMinutes(1) else c
        }
        if (s.quietEnabled) {
            val qs = hm(s.quietStart)
            val qe = hm(s.quietEnd)
            if (inQuiet(t, qs, qe)) t = quietEndAfter(t, qe)
        }
        return t
    }

    /** True if the regular slot after [lastFire] has come (used when an alarm may be a pop-up retry). */
    fun isDue(now: LocalDateTime, s: ScheduleSettings, lastFire: LocalDateTime?): Boolean =
        lastFire != null && !nextFire(lastFire, s, lastFire).isAfter(now)
}

/**
 * Android only (Windows has no lock screen problem): a pop-up that came due while the phone
 * was locked is tried again every [STEP_MINUTES] until [until], then falls back as before.
 */
object PopupRetry {
    const val STEP_MINUTES = 2L
    const val MAX_MINUTES = 20L

    /** Last retry time: 20 min, or half the way to the next regular message, never into quiet hours. */
    fun until(fired: LocalDateTime, s: ScheduleSettings, nextRegular: LocalDateTime): LocalDateTime {
        val half = java.time.Duration.between(fired, nextRegular).toMinutes() / 2
        var u = fired.plusMinutes(minOf(MAX_MINUTES, maxOf(0L, half)))
        if (s.mode == "interval" && s.quietEnabled) {
            val qs = Schedule.hm(s.quietStart)
            if (qs != Schedule.hm(s.quietEnd)) {
                var start = fired.toLocalDate().atStartOfDay().plusMinutes(qs.toLong())
                if (!start.isAfter(fired)) start = start.plusDays(1)
                if (start.isBefore(u)) u = start.minusMinutes(1)
            }
        }
        return u
    }

    /** Worth retrying at all: at least one retry fits before [until]. */
    fun worthIt(fired: LocalDateTime, until: LocalDateTime): Boolean =
        !fired.plusMinutes(STEP_MINUTES).isAfter(until)

    /** When to check next: in [STEP_MINUTES], but not after [until] (the last check is at [until]). */
    fun nextCheck(now: LocalDateTime, until: LocalDateTime): LocalDateTime {
        val step = now.plusMinutes(STEP_MINUTES)
        return when {
            step.isBefore(until) -> step
            until.isAfter(now) -> until
            else -> now.plusSeconds(5)
        }
    }

    /** Still inside the window (a few seconds early counts: alarms are not to the second). */
    fun open(now: LocalDateTime, until: LocalDateTime): Boolean = now.isBefore(until.minusSeconds(5))
}

/**
 * Android only: «ذكّرني بعد ساعة» on a verse. No message goes out for an hour, then one does,
 * whatever the schedule (that's what the button promises), and the schedule carries on from there.
 * The end time stays saved until that message goes out, so a late alarm or a reboot can't lose it.
 */
object Snooze {
    const val MINUTES = 60L

    /** Whole minutes, like the schedule. */
    fun until(now: LocalDateTime): LocalDateTime = now.plusMinutes(MINUTES).withSecond(0).withNano(0)

    /** Still silent. A time further away than a snooze can be means the clock was moved back: ignored. */
    fun active(now: LocalDateTime, until: LocalDateTime?): Boolean =
        until != null && now.isBefore(until) && !until.isAfter(now.plusMinutes(MINUTES))

    /** [Schedule.nextFire], or the end of the snooze (out of quiet hours) while its message is still to come. */
    fun nextFire(now: LocalDateTime, s: ScheduleSettings, lastFire: LocalDateTime?, until: LocalDateTime?): LocalDateTime {
        if (until == null || until.isAfter(now.plusMinutes(MINUTES))) return Schedule.nextFire(now, s, lastFire)
        val from = maxOf(now, until.minusMinutes(1)) // passed without a message: in a minute, like any missed one
        if (s.mode != "interval") return from.withSecond(0).withNano(0).plusMinutes(1) // quiet hours are for intervals only
        return Schedule.nextFire(from, s.copy(intervalMinutes = 1), from)
    }
}

// ---------------------------------------------------------------- shuffle bag

/**
 * Android only for now: the shuffle bag with «دي لمستني». Every verse comes once per round, a
 * loved one [LOVED_TIMES] times, and never the same verse twice in a row.
 */
object Bag {
    const val LOVED_TIMES = 3

    /** A new round. [last] is the verse shown last, so the round doesn't open with it if it can help it. */
    fun fill(active: List<String>, loved: Set<String>, last: String?, rnd: Random = Random.Default): List<String> {
        // Copy i of n lands somewhere in the i-th n-th of the round: spread out, not bunched up.
        val order = active.flatMap { id ->
            val n = if (id in loved) LOVED_TIMES else 1
            (0 until n).map { i -> (i + rnd.nextDouble()) / n to id }
        }.sortedBy { it.first }.map { it.second }
        val out = ArrayList<String>(order.size)
        val held = ArrayList<String>() // would repeat the one before: waits for the next free place
        for (id in order) {
            if (id == (out.lastOrNull() ?: last)) held.add(id) else out.add(id)
            val i = held.indexOfFirst { it != (out.lastOrNull() ?: last) }
            if (i >= 0) out.add(held.removeAt(i))
        }
        // Extra copies with no free place are dropped (few verses); a verse itself never is.
        for (id in held) if (id !in out) out.add(id)
        return out
    }

    /** Just loved: its extra copies go into the round already running, so it's felt right away. */
    fun love(bag: MutableList<String>, id: String, last: String?, rnd: Random = Random.Default) {
        while (bag.count { it == id } < LOVED_TIMES) {
            val free = (0..bag.size).filter { i ->
                (if (i == 0) last else bag[i - 1]) != id && bag.getOrNull(i) != id
            }
            bag.add(free.randomOrNull(rnd) ?: return, id)
        }
    }

    /** No longer loved: back to at most once in this round. */
    fun unlove(bag: MutableList<String>, id: String) {
        val first = bag.indexOf(id)
        if (first < 0) return
        bag.removeAll { it == id }
        bag.add(first, id)
    }
}

// ---------------------------------------------------------------- search

object Arabic {
    private val DIACRITICS = Regex("[ؐ-ًؚ-ٰٟۖ-ۭـ]")
    private val MAP = mapOf('أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا', 'ى' to 'ي', 'ة' to 'ه', 'ؤ' to 'و', 'ئ' to 'ي')

    fun normalize(s: String): String =
        DIACRITICS.replace(s, "").map { MAP[it] ?: it }.joinToString("").replace(Regex("\\s+"), " ").trim()
}

// ---------------------------------------------------------------- text

/**
 * The Tanzil file starts ayah 1 of every surah except al-Fatiha (where it IS the ayah) and
 * at-Tawba (which has none) with the basmala. It is not part of that ayah, so it is dropped
 * when the text is loaded; the file itself stays exactly as Tanzil ships it.
 * Same as windows/rasayel/core/quran.py, checked against data/text_tests.json.
 */
object QuranText {
    const val BASMALA_WORDS = 4
    private val NO_STRIP = setOf(1, 9)

    /** Text version of saved word ids: 1 = word numbers counted the basmala, 2 = they don't. */
    const val TEXT_VERSION = 2

    // Waqf and section marks stand alone between spaces in the Tanzil text, so they count as
    // "words" in ids. They can't be chosen as the first or last word of a part.
    private val MARKS = Regex("^[ۖ-ۜ۞۩]+$")

    fun stripBasmala(s: Int, a: Int, text: String): String {
        if (a != 1 || s in NO_STRIP) return text
        val words = text.split(" ")
        if (words.size <= BASMALA_WORDS || Arabic.normalize(words[0]) != "بسم") return text
        return words.drop(BASMALA_WORDS).joinToString(" ")
    }

    /**
     * A saved id from text version 1 (word numbers counted the basmala) in today's numbering.
     * Null if it can't be kept: a bad id, or a part that was only the basmala.
     */
    fun migrateId(id: String): String? {
        val ref = runCatching { VerseRef.parse(id) }.getOrNull() ?: return null
        if (!ref.isPartial || ref.start != 1 || ref.surah in NO_STRIP) return ref.toId()
        val wt = ref.wordTo!! - BASMALA_WORDS
        if (wt < 1) return null
        val wf = maxOf(1, ref.wordFrom!! - BASMALA_WORDS)
        return VerseRef(ref.surah, 1, 1, wf, wt).toId()
    }

    /** A waqf/section mark standing alone, not a real word. */
    fun isMark(word: String): Boolean = MARKS.matches(word)

    /**
     * The rub el hizb sign (۞) marks where a quarter of a hizb starts. The Tanzil text puts it in
     * front of those ayat as a word of its own. It isn't part of the ayah, so the apps don't show
     * it: it's left out of displayed text only. The loaded text keeps it, so word numbers in ids
     * (which count it) stay the same.
     */
    const val RUB_MARK = "\u06DE"

    /** Text as the apps show it: without the rub el hizb sign. */
    fun display(text: String): String = text.split(" ").filter { it != RUB_MARK }.joinToString(" ")
}
