package io.github.ahmedkirak.rasayel

import android.app.Notification
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.VerseRef
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Showing one verse: notification, pop-up, fallbacks, and the locked-phone retry. */
@RunWith(AndroidJUnit4::class)
class DeliveryTest {
    @get:Rule val reset = ResetRule()
    private val ctx get() = Env.ctx
    private val store get() = Env.store()
    private var popupShown = false

    @After fun clearPopup() { if (popupShown) Env.waitPopupGone() }

    /** Quiet hours off unless a test sets them, so the 20-minute window never depends on the clock. */
    private fun popupMode(fallback: Boolean = true, quiet: Boolean = false) = Env.setState {
        it.display = "popup"; it.popupFallback = fallback; it.popupSeconds = 2
        if (!quiet) it.settings = it.settings.copy(quietEnabled = false)
    }

    private fun lastLog() = Env.state().log.first().msg

    // ---------------------------------------------------------------- notification mode

    @Test fun tcD01_notificationShowsTheVerse() {
        val st = Alarms.fireOne(ctx, store)
        val id = st.lastVerse!!
        val n = Env.awaitVerseNotification()
        assertNotNull("no notification posted", n)
        val q = Quran.get(ctx)
        val ref = VerseRef.parse(id)
        assertEquals(q.label(ref), n!!.notification.extras.getString(Notification.EXTRA_TITLE))
        assertEquals(SystemFont.verse(q.text(ref)), n.notification.extras.getCharSequence(Notification.EXTRA_TEXT).toString())
        assertEquals(Notifier.CH_VERSE, n.notification.channelId)
        assertNotNull("tapping must open the app", n.notification.contentIntent)
        assertTrue(lastLog().startsWith("إشعار"))
    }

    @Test fun tcD02_fireRecordsLastFireAndVerse() {
        val before = Env.now().minusSeconds(1)
        val st = Alarms.fireOne(ctx, store)
        assertTrue(st.lastFire!!.isAfter(before))
        assertTrue(st.lastVerse in store.active(st))
        assertTrue(st.log.first().msg.endsWith(st.lastVerse!!))
    }

    @Test fun tcD03_testButtonDoesNotMoveTheSchedule() {
        val lf = Env.now().minusMinutes(30).withNano(0)
        Env.setState { it.lastFire = lf }
        val st = Alarms.fireOne(ctx, store, prefix = "تجربة: ", setLastFire = false)
        assertEquals(lf, st.lastFire)
        assertTrue(st.log.first().msg.startsWith("تجربة: "))
    }

    @Test fun tcD04_noActiveVersesShowsNothing() {
        Env.setState { st -> Merge.active(store.catalog, st.user).forEach { Merge.remove(store.catalog, st.user, it) } }
        val st = Alarms.fireOne(ctx, store)
        assertNull(Env.verseNotification())
        assertEquals("مفيش آيات شغالة", st.log.first().msg)
    }

    @Test fun tcD05_newVersesNotification() {
        Notifier.showNewVerses(ctx, 3)
        assertTrue(Env.waitUntil(3000) { Env.notifications().any { it.id == 2 } })
        Env.nm.cancelAll()
        assertTrue(Env.waitUntil(5000) { Env.notifications().none { it.id == 2 } }) // cancel lands a bit later on old Android
        Notifier.showNewVerses(ctx, 0) // nothing new: nothing shown
        Thread.sleep(1000)
        assertFalse(Env.notifications().any { it.id == 2 })
    }

    @Test fun tcD06_channelsExist() {
        Notifier.ensureChannels(ctx)
        assertNotNull(Env.nm.getNotificationChannel(Notifier.CH_VERSE))
        assertNotNull(Env.nm.getNotificationChannel(Notifier.CH_NEWS))
    }

    // ---------------------------------------------------------------- pop-up mode

    @Test fun tcD10_popupWhenPhoneIsOpen() {
        popupMode()
        val st = Alarms.fireOne(ctx, store)
        popupShown = true
        assertTrue("log: ${st.log.first().msg}", st.log.first().msg.startsWith("كارت"))
        assertNull("no notification when the pop-up showed", Env.verseNotification())
        assertNull(st.pendingPopup)
    }

    @Test fun tcD11_popupInEveryTheme() {
        listOf("light", "dark", "system").forEach { theme ->
            assertTrue("pop-up failed in $theme", Popup.show(ctx, "2:286#1-6", theme, 2))
        }
        popupShown = true
    }

    @Test fun tcD12_popupForEveryCatalogVerse() {
        store.catalog.verses.forEach { assertTrue("pop-up failed for ${it.id}", Popup.show(ctx, it.id, "system", 2)) }
        popupShown = true
    }

    @Test fun tcD13_noOverlayPermissionFallsBackToNotification() {
        popupMode(fallback = true)
        Env.overlay(false)
        val st = Alarms.fireOne(ctx, store)
        assertNotNull(Env.awaitVerseNotification())
        assertTrue(st.log.first().msg.contains("مفيش إذن الظهور فوق التطبيقات"))
        assertNull(st.pendingPopup) // no permission: nothing to wait for
    }

    @Test fun tcD14_noOverlayPermissionStillNotifiesWithFallbackOff() {
        // "if the phone is locked" is only about a locked phone: without the permission the
        // pop-up can never show, so the verse comes as a notification (new installs skip the
        // permission often, and start with the fallback off)
        popupMode(fallback = false)
        Env.overlay(false)
        val st = Alarms.fireOne(ctx, store)
        assertNotNull(Env.awaitVerseNotification())
        assertTrue(st.log.first().msg.contains("مفيش إذن الظهور فوق التطبيقات"))
        assertNull(st.pendingPopup)
    }

    // ---------------------------------------------------------------- locked phone

    @Test fun tcD20_lockedPhoneWaitsInsteadOfFallingBack() {
        popupMode(fallback = true)
        Env.screenOff()
        val st = Alarms.fireOne(ctx, store)
        assertNull("must not notify right away", Env.verseNotification())
        assertEquals(st.lastVerse, st.pendingPopup)
        val until = st.pendingUntil!!
        assertTrue(until.isAfter(Env.now().plusMinutes(19)) && until.isBefore(Env.now().plusMinutes(21)))
        assertTrue(st.log.first().msg.contains("هحاول تاني"))
    }

    @Test fun tcD21_retryWhileStillLockedKeepsWaiting() {
        popupMode()
        Env.screenOff()
        val id = Alarms.fireOne(ctx, store).pendingPopup!!
        Alarms.retryPopup(ctx, store)
        assertEquals(id, Env.state().pendingPopup)
        assertNull(Env.verseNotification())
    }

    @Test fun tcD22_retryAfterUnlockShowsThePopup() {
        popupMode()
        Env.screenOff()
        val id = Alarms.fireOne(ctx, store).pendingPopup!!
        Env.screenOn()
        Alarms.retryPopup(ctx, store)
        popupShown = true
        val st = Env.state()
        assertNull(st.pendingPopup)
        assertNull(st.pendingUntil)
        assertEquals("كارت (بعد ما الموبايل اتفتح) · $id", st.log.first().msg)
        assertNull(Env.verseNotification())
    }

    @Test fun tcD23_stillLockedAtTheEndFallsBackToNotification() {
        popupMode(fallback = true)
        Env.screenOff()
        val id = Alarms.fireOne(ctx, store).pendingPopup!!
        Env.setState { it.pendingUntil = Env.now().minusSeconds(1) }
        Alarms.retryPopup(ctx, store)
        val st = Env.state()
        assertNull(st.pendingPopup)
        assertNotNull(Env.awaitVerseNotification())
        assertEquals("إشعار (الموبايل فضل مقفول) · $id", st.log.first().msg)
    }

    @Test fun tcD24_stillLockedAtTheEndNoFallbackKeepsTheVerse() {
        popupMode(fallback = false)
        Env.screenOff()
        val id = Alarms.fireOne(ctx, store).pendingPopup!!
        Env.setState { it.pendingUntil = Env.now().minusSeconds(1) }
        Alarms.retryPopup(ctx, store)
        val st = Env.state()
        assertNull(st.pendingPopup)
        assertNull(Env.verseNotification())
        assertEquals(id, st.bag.first())
    }

    @Test fun tcD25_switchedToNotificationsWhileWaiting() {
        popupMode()
        Env.screenOff()
        val id = Alarms.fireOne(ctx, store).pendingPopup!!
        Env.setState { it.display = "notification" }
        Alarms.retryPopup(ctx, store)
        assertNull(Env.state().pendingPopup)
        assertEquals(VerseRef.parse(id).let { Quran.get(ctx).label(it) },
            Env.awaitVerseNotification()!!.notification.extras.getString(Notification.EXTRA_TITLE))
    }

    @Test fun tcD26_verseRemovedWhileWaitingIsDropped() {
        popupMode()
        Env.screenOff()
        val id = Alarms.fireOne(ctx, store).pendingPopup!!
        Env.setState { Merge.remove(store.catalog, it.user, id) }
        Env.screenOn()
        val logBefore = Env.state().log.size
        Alarms.retryPopup(ctx, store)
        val st = Env.state()
        assertNull(st.pendingPopup)
        assertNull(Env.verseNotification())
        assertEquals(logBefore, st.log.size)
    }

    @Test fun tcD27_stalePendingIsDroppedQuietly() {
        popupMode()
        Env.setState { it.pendingPopup = store.catalog.verses.first().id; it.pendingUntil = Env.now().minusHours(2) }
        Alarms.retryPopup(ctx, store)
        assertNull(Env.state().pendingPopup)
        assertNull(Env.verseNotification())
    }

    @Test fun tcD28_permissionLostWhileWaitingFallsBack() {
        popupMode(fallback = true)
        Env.screenOff()
        Alarms.fireOne(ctx, store)
        Env.overlay(false)
        Alarms.retryPopup(ctx, store)
        assertNull(Env.state().pendingPopup)
        assertNotNull(Env.awaitVerseNotification())
        assertTrue(Env.state().log.first().msg.contains("مفيش إذن الظهور فوق التطبيقات"))
    }

    @Test fun tcD29_shortIntervalHasNoRoomSoFallsBackAtOnce() {
        Env.setState { it.settings = it.settings.copy(intervalMinutes = 1) }
        popupMode(fallback = true)
        Env.screenOff()
        val st = Alarms.fireOne(ctx, store)
        assertNull(st.pendingPopup)
        assertNotNull(Env.awaitVerseNotification())
        assertTrue(st.log.first().msg.contains("الموبايل مقفول"))
    }

    @Test fun tcD30_lockedRetryWindowStopsBeforeQuietHours() {
        val now = Env.now()
        val qs = now.plusMinutes(10)
        Env.setState {
            it.settings = it.settings.copy(quietEnabled = true, quietStart = "%02d:%02d".format(qs.hour, qs.minute),
                quietEnd = "%02d:%02d".format(now.plusHours(3).hour, now.plusHours(3).minute))
        }
        popupMode(quiet = true)
        Env.screenOff()
        val st = Alarms.fireOne(ctx, store)
        assertNotNull(st.pendingPopup)
        assertTrue("until ${st.pendingUntil} should be before quiet hours at $qs", st.pendingUntil!!.isBefore(qs.withSecond(0).withNano(0)))
    }
}
