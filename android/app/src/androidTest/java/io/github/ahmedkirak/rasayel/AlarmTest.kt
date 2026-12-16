package io.github.ahmedkirak.rasayel

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ahmedkirak.rasayel.core.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration

/** Booking alarms, the alarm receiver end to end, and a real alarm firing (also in Doze). */
@RunWith(AndroidJUnit4::class)
class AlarmTest {
    @get:Rule val reset = ResetRule()
    private val ctx get() = Env.ctx
    private val store get() = Env.store()

    private fun fireReceiver() = ctx.sendBroadcast(Intent(ctx, AlarmReceiver::class.java))

    // ---------------------------------------------------------------- booking

    @Test fun tcA01_scheduleBooksOneAlarm() {
        val next = Alarms.scheduleNext(ctx, Env.state())
        assertNotNull(next)
        assertTrue("no alarm in dumpsys", Env.waitUntil(3000) { Env.hasAlarm() })
        assertEquals("exactly one alarm: ${Env.alarmLines()}", 1, Env.alarmLines().size)
    }

    @Test fun tcA02_switchedOffCancelsTheAlarm() {
        Alarms.scheduleNext(ctx, Env.state())
        assertTrue(Env.waitUntil(3000) { Env.hasAlarm() })
        val off = Env.setState { it.active = false }
        assertNull(Alarms.scheduleNext(ctx, off))
        assertTrue("alarm still there: ${Env.alarmLines()}", Env.waitUntil(3000) { !Env.hasAlarm() })
    }

    @Test fun tcA03_rebookingReplacesNotAdds() {
        repeat(5) { Alarms.scheduleNext(ctx, Env.state()) }
        Env.waitUntil(3000) { Env.hasAlarm() }
        assertEquals(1, Env.alarmLines().size)
    }

    @Test fun tcA04_nextTimeFollowsTheSettings() {
        val st = Env.setState { it.settings = it.settings.copy(intervalMinutes = 10, quietEnabled = false); it.lastFire = Env.now() }
        val next = Alarms.scheduleNext(ctx, st)!!
        val mins = Duration.between(Env.now(), next).toMinutes()
        assertTrue("next in $mins min", mins in 8..10)
    }

    @Test fun tcA05_exactAlarmsAllowed() {
        assertTrue("SCHEDULE_EXACT_ALARM should be allowed in tests", Alarms.canExact(ctx))
    }

    @Test fun tcA06_safeSchedulingNeverThrows() {
        assertNotNull(Alarms.scheduleNextSafely(ctx, null))
        assertNotNull(Alarms.scheduleNextSafely(ctx, Env.state()))
    }

    @Test fun tcA07_everyModeBooksAnAlarm() {
        listOf("interval", "fixed", "random").forEach { mode ->
            val st = Env.setState { it.settings = it.settings.copy(mode = mode) }
            val next = Alarms.scheduleNext(ctx, st)!!
            assertTrue("$mode: next $next not in the future", next.isAfter(Env.now().minusMinutes(1)))
            assertTrue("$mode: no alarm", Env.waitUntil(3000) { Env.hasAlarm() })
        }
    }

    // ---------------------------------------------------------------- receiver

    @Test fun tcA10_alarmReceiverShowsAVerseAndBooksTheNext() {
        fireReceiver()
        assertTrue("no notification", Env.waitUntil { Env.verseNotification() != null })
        assertTrue(Env.waitUntil { Env.state().log.firstOrNull()?.msg?.startsWith("الجاية") == true })
        val st = Env.state()
        assertNotNull(st.lastFire)
        assertTrue(Env.waitUntil(3000) { Env.hasAlarm() })
    }

    @Test fun tcA11_receiverDoesNothingWhenSwitchedOff() {
        Env.setState { it.active = false }
        fireReceiver()
        Thread.sleep(3000)
        assertNull(Env.verseNotification())
        assertNull(Env.state().lastFire)
        assertFalse(Env.hasAlarm())
    }

    @Test fun tcA12_receiverSurvivesACorruptStateFile() {
        java.io.File(ctx.filesDir, "state.json").writeText("garbage")
        // starting over gives the new-install settings (pop-up); without the overlay permission
        // that comes as a notification, which this test can see (and no pop-up covers later tests)
        Env.overlay(false)
        fireReceiver()
        assertTrue(Env.waitUntil { Env.verseNotification() != null })
        assertTrue(java.io.File(ctx.filesDir, "state.json.bad").exists())
        assertTrue(Env.waitUntil(3000) { Env.hasAlarm() })
    }

    @Test fun tcA13_retryAlarmDoesNotPickANewVerse() {
        val lf = Env.now().minusMinutes(3).withNano(0)
        val id = store.catalog.verses.first().id
        Env.setState {
            it.display = "popup"; it.popupSeconds = 2; it.lastFire = lf; it.lastVerse = "93:3"
            it.pendingPopup = id; it.pendingUntil = Env.now().plusMinutes(15)
        }
        fireReceiver()
        assertTrue(Env.waitUntil { Env.state().pendingPopup == null })
        val st = Env.state()
        assertEquals(lf, st.lastFire)       // the schedule didn't move
        assertEquals("93:3", st.lastVerse)  // no new verse was picked
        assertTrue(st.log.any { it.msg == "كارت (بعد ما الموبايل اتفتح) · $id" })
        Env.waitPopupGone()
    }

    @Test fun tcA14_retryWhileLockedBooksACheckSoon() {
        val id = store.catalog.verses.first().id
        Env.setState {
            it.display = "popup"; it.lastFire = Env.now(); it.pendingPopup = id; it.pendingUntil = Env.now().plusMinutes(15)
        }
        Env.screenOff()
        fireReceiver()
        assertTrue(Env.waitUntil { Env.state().log.firstOrNull()?.msg?.startsWith("الجاية") == true })
        assertEquals(id, Env.state().pendingPopup) // still waiting
        assertTrue(Env.hasAlarm())
    }

    @Test fun tcA15_dueRegularMessageStillGoesOutDuringARetry() {
        // A settings change made the regular message due while a pop-up was still waiting: both happen.
        val st0 = Env.setState {
            it.settings = it.settings.copy(intervalMinutes = 5, quietEnabled = false); it.lastFire = Env.now().minusMinutes(6)
            it.pendingPopup = store.catalog.verses.first().id; it.pendingUntil = Env.now().minusSeconds(1)
        }
        assertTrue(Schedule.isDue(Env.now(), st0.settings, st0.lastFire))
        fireReceiver()
        assertTrue(Env.waitUntil { Env.state().log.firstOrNull()?.msg?.startsWith("الجاية") == true })
        val st = Env.state()
        assertNull(st.pendingPopup)
        assertTrue("a new message should have gone out", st.lastFire!!.isAfter(Env.now().minusMinutes(1)))
    }

    // ---------------------------------------------------------------- real alarms (slow: ~1-2 min each)

    /** Book for the next minute and wait for Android to fire it for real. */
    private fun realAlarm(doze: Boolean) {
        val st = Env.setState { it.settings = it.settings.copy(intervalMinutes = 1, quietEnabled = false); it.lastFire = Env.now() }
        val next = Alarms.scheduleNext(ctx, st)!!
        // Plain Android images ship with Doze turned off (config_enableAutoPowerModes);
        // phones have it on already. Note how it was, to leave it that way afterwards.
        val dozeWasOn = Env.sh("dumpsys deviceidle enabled deep").trim() == "1"
        if (doze) {
            Env.screenOff()
            Env.sh("dumpsys deviceidle enable deep")
            val forced = Env.sh("dumpsys deviceidle force-idle")
            val state = Env.sh("dumpsys deviceidle get deep")
            assertTrue("device did not enter deep idle: $forced / $state", state.contains("IDLE"))
        }
        try {
            val waitMs = Duration.between(Env.now(), next).toMillis() + 60_000
            assertTrue("alarm for $next never fired (doze=$doze)", Env.waitUntil(waitMs) { Env.verseNotification() != null })
        } finally {
            // Screen on first: with the screen off and Doze on, the device may go back to sleep
            // in the middle of this cleanup (seen on API 29: the whole run then hung).
            runCatching { Env.screenOn() }
            Env.sh("dumpsys deviceidle unforce")
            if (doze && !dozeWasOn) Env.sh("dumpsys deviceidle disable deep")
        }
    }

    @SlowTest @Test fun tcA20_realAlarmFires() = realAlarm(doze = false)

    @SlowTest @Test fun tcA21_realAlarmFiresInDoze() = realAlarm(doze = true)
}
