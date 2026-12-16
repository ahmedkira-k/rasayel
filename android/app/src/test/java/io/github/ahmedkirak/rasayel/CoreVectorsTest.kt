package io.github.ahmedkirak.rasayel

import io.github.ahmedkirak.rasayel.core.Arabic
import io.github.ahmedkirak.rasayel.core.Catalog
import io.github.ahmedkirak.rasayel.core.CatalogEntry
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.Mulberry32
import io.github.ahmedkirak.rasayel.core.QuranText
import io.github.ahmedkirak.rasayel.core.Schedule
import io.github.ahmedkirak.rasayel.core.ScheduleSettings
import io.github.ahmedkirak.rasayel.core.UserState
import io.github.ahmedkirak.rasayel.core.VerseRef
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.time.LocalDateTime

/** Same vectors as windows/tests/test_core.py: the two apps must agree exactly. */
class CoreVectorsTest {
    private val data = File(System.getProperty("dataDir") ?: "../../data")
    private fun json(name: String) = JSONObject(File(data, name).readText())
    private fun JSONArray.strings() = (0 until length()).map { getString(it) }

    @Test fun ids() {
        listOf("94:6", "65:2-3", "2:286#1-9").forEach { assertEquals(it, VerseRef.parse(it).toId()) }
    }

    @Test fun idVectors() {
        val v = json("merge_tests.json").getJSONObject("ids")
        val valid = v.getJSONObject("valid")
        valid.keys().forEach { assertEquals(valid.getString(it), VerseRef.parse(it).toId()) }
        v.getJSONArray("invalid").strings().forEach { bad ->
            assertEquals("should refuse '$bad'", true, runCatching { VerseRef.parse(bad) }.isFailure)
        }
    }

    @Test fun rng() {
        val v = json("schedule_tests.json")
        val r = Mulberry32(v.getInt("rng_seed"))
        val want = v.getJSONArray("rng_first")
        for (i in 0 until want.length()) assertEquals(want.getLong(i), r.nextU32())
    }

    @Test fun schedule() {
        val cases = json("schedule_tests.json").getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val s = c.getJSONObject("settings")
            val d = ScheduleSettings()
            val settings = ScheduleSettings(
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
            )
            val last = if (c.isNull("last_fire")) null else LocalDateTime.parse(c.getString("last_fire"))
            val got = Schedule.nextFire(LocalDateTime.parse(c.getString("now")), settings, last)
            assertEquals("case $i: $c", c.getString("expected"), got.toString())
        }
    }

    @Test fun merge() {
        val v = json("merge_tests.json")
        val co = v.getJSONObject("catalog")
        val arr = co.getJSONArray("verses")
        val cat = Catalog(co.getInt("catalog_version"), (0 until arr.length()).map {
            arr.getJSONObject(it).let { e -> CatalogEntry(e.getString("id"), e.getInt("added_in")) }
        })
        val cases = v.getJSONArray("cases")
        for (i in 0 until cases.length()) {
            val c = cases.getJSONObject(i)
            val s0 = c.getJSONObject("state")
            val st = UserState(s0.getInt("seen_catalog_version"),
                s0.getJSONArray("disabled_defaults").strings().toMutableList(),
                s0.getJSONArray("custom").strings().toMutableList())
            val ops = c.getJSONArray("ops")
            for (j in 0 until ops.length()) {
                val op = ops.getJSONArray(j)
                when (op.getString(0)) {
                    "add" -> Merge.add(cat, st, op.getString(1))
                    "remove" -> Merge.remove(cat, st, op.getString(1))
                    "restore" -> Merge.restoreDefaults(st)
                    "seen" -> Merge.markSeen(cat, st)
                }
            }
            val e = c.getJSONObject("expected_state")
            assertEquals("case $i", e.getInt("seen_catalog_version"), st.seenCatalogVersion)
            assertEquals("case $i", e.getJSONArray("disabled_defaults").strings(), st.disabledDefaults)
            assertEquals("case $i", e.getJSONArray("custom").strings(), st.custom)
            assertEquals("case $i", c.getJSONArray("expected_active").strings(), Merge.active(cat, st))
            assertEquals("case $i", c.getJSONArray("expected_new").strings(), Merge.new(cat, st))
        }
    }

    @Test fun normalize() {
        assertEquals("فان مع العسر يسرا", Arabic.normalize("فَإِنَّ مَعَ ٱلْعُسْرِ يُسْرًا"))
    }

    @Test fun text() {
        val v = json("text_tests.json")
        val strip = v.getJSONArray("basmala_strip")
        for (i in 0 until strip.length()) {
            val c = strip.getJSONObject(i)
            assertEquals("strip $c", c.getString("expected"), QuranText.stripBasmala(c.getInt("surah"), c.getInt("ayah"), c.getString("text")))
        }
        val mig = v.getJSONObject("migrate_ids")
        mig.keys().forEach { old ->
            assertEquals("migrate $old", if (mig.isNull(old)) null else mig.getString(old), QuranText.migrateId(old))
        }
        val marks = v.getJSONObject("marks")
        marks.keys().forEach { w -> assertEquals("mark '$w'", marks.getBoolean(w), QuranText.isMark(w)) }
        val disp = v.getJSONArray("display")
        for (i in 0 until disp.length()) {
            val c = disp.getJSONObject(i)
            assertEquals("display $c", c.getString("expected"), QuranText.display(c.getString("text")))
        }
    }
}
