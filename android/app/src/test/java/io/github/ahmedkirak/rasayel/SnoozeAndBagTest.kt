package io.github.ahmedkirak.rasayel

import io.github.ahmedkirak.rasayel.core.Bag
import io.github.ahmedkirak.rasayel.core.Schedule
import io.github.ahmedkirak.rasayel.core.ScheduleSettings
import io.github.ahmedkirak.rasayel.core.Snooze
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import kotlin.random.Random

/** «ذكّرني بعد ساعة» and «دي لمستني»: the pure rules (Android only, so not in the shared vectors). */
class SnoozeAndBagTest {
    private fun t(s: String) = LocalDateTime.parse("2026-12-25T$s")
    private val every5 = ScheduleSettings(intervalMinutes = 5, quietEnabled = false)

    @Test fun snoozeLastsAnHourInWholeMinutes() {
        val now = t("10:20:40")
        val until = Snooze.until(now)
        assertEquals(t("11:20:00"), until)
        assertTrue(Snooze.active(now, until))
        assertTrue(Snooze.active(t("11:19:59"), until))
        assertFalse(Snooze.active(t("11:20:00"), until))
        assertFalse(Snooze.active(now, null))
    }

    @Test fun clockMovedBackEndsTheSnooze() =
        assertFalse(Snooze.active(t("07:00:00"), Snooze.until(t("10:20:00"))))

    /** The button says "in an hour", so a verse comes then in every mode, however long the interval. */
    @Test fun aMessageComesWhenTheHourIsOverInEveryMode() {
        val until = t("11:20:00")
        for (s in listOf(every5, every5.copy(intervalMinutes = 360), ScheduleSettings(mode = "fixed", fixedTimes = listOf("11:00", "15:00")),
            ScheduleSettings(mode = "random"))) for (last in listOf(null, t("10:17:00")))
            assertEquals("$s", until, Snooze.nextFire(t("10:20:30"), s, last, until))
    }

    @Test fun aLateAlarmOrARebootDoesNotLoseIt() {
        for (s in listOf(every5.copy(intervalMinutes = 360), ScheduleSettings(mode = "fixed", fixedTimes = listOf("23:00")))) {
            assertEquals(t("11:21:00"), Snooze.nextFire(t("11:20:10"), s, t("10:17:00"), t("11:20:00")))
            assertEquals(t("15:01:00"), Snooze.nextFire(t("15:00:00"), s, t("10:17:00"), t("11:20:00")))
        }
    }

    @Test fun quietHoursStillCountAfterTheSnooze() {
        val s = every5.copy(quietEnabled = true, quietStart = "23:00", quietEnd = "07:00")
        assertEquals(LocalDateTime.parse("2026-12-26T07:00"), Snooze.nextFire(t("22:30:00"), s, t("22:28:00"), t("23:30:00")))
    }

    @Test fun noSnoozeOrAClockMovedBackIsThePlainSchedule() {
        for (u in listOf(null, t("13:00:00")))
            assertEquals(Schedule.nextFire(t("10:20:00"), every5, t("10:17:00")), Snooze.nextFire(t("10:20:00"), every5, t("10:17:00"), u))
    }

    // ---------------------------------------------------------------- bag

    private val ids = (1..44).map { "2:$it" }

    private fun noneTwiceInARow(l: List<String>) = l.zipWithNext().none { (a, b) -> a == b }

    @Test fun withoutLovedEveryVerseComesOnce() = repeat(200) { seed ->
        val bag = Bag.fill(ids, emptySet(), "2:7", Random(seed))
        assertEquals(ids.sorted(), bag.sorted())
        assertNotEquals("2:7", bag.first())
    }

    @Test fun lovedComeThreeTimesTheRestOnceNeverInARow() = repeat(200) { seed ->
        val loved = setOf("2:3", "2:9")
        val bag = Bag.fill(ids, loved, "2:3", Random(seed))
        ids.forEach { assertEquals(it, if (it in loved) 3 else 1, bag.count { b -> b == it }) }
        assertTrue(noneTwiceInARow(bag))
        assertNotEquals("2:3", bag.first())
    }

    @Test fun smallListsNeverLoseAVerseOrRepeatInARow() {
        assertEquals(listOf("a"), Bag.fill(listOf("a"), setOf("a"), "a"))
        assertEquals(emptyList<String>(), Bag.fill(emptyList(), setOf("a"), null))
        for (n in 2..5) for (lovedCount in 0..n) repeat(200) { seed ->
            val act = ids.take(n)
            val bag = Bag.fill(act, act.take(lovedCount).toSet(), act.first(), Random(seed))
            assertEquals(act.toSet(), bag.toSet())
            assertTrue("$bag", noneTwiceInARow(bag))
        }
    }

    @Test fun lovingAddsCopiesToTheRunningRoundAndUnlovingTakesThemOut() = repeat(200) { seed ->
        val bag = ids.toMutableList()
        Bag.love(bag, "2:5", "2:5", Random(seed))
        assertEquals(3, bag.count { it == "2:5" })
        assertTrue(noneTwiceInARow(bag))
        assertNotEquals("2:5", bag.first())
        Bag.unlove(bag, "2:5")
        assertEquals(ids.sorted(), bag.sorted())
        Bag.unlove(bag, "9:9") // not in this round: nothing to do
        assertEquals(44, bag.size)
    }

    @Test fun lovingInAnEmptyOrTinyRoundIsSafe() {
        val empty = mutableListOf<String>()
        Bag.love(empty, "a", "a")
        assertEquals(emptyList<String>(), empty)
        val one = mutableListOf("b")
        Bag.love(one, "a", null)
        assertEquals(listOf("a", "b", "a"), one)
    }
}
