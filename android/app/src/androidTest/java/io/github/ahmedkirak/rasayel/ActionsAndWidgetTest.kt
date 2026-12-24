package io.github.ahmedkirak.rasayel

import android.app.Notification
import android.appwidget.AppWidgetManager
import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ahmedkirak.rasayel.core.Snooze
import io.github.ahmedkirak.rasayel.core.VerseRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.time.Duration

/** The buttons on the verse notification, pressed for real, and the home screen widget's picture. */
@RunWith(AndroidJUnit4::class)
class ActionsAndWidgetTest {
    @get:Rule val reset = ResetRule()
    private val ctx get() = Env.ctx
    private val store get() = Env.store()

    private fun title() = Env.verseNotification()?.notification?.extras?.getString(Notification.EXTRA_TITLE)
    private fun label(id: String) = Quran.get(ctx).label(VerseRef.parse(id))

    /** Sends the button's own PendingIntent, as the notification shade does. */
    private fun press(name: String) {
        val a = Env.awaitVerseNotification()!!.notification.actions.first { it.title.toString() == name }
        a.actionIntent.send()
    }

    // ---------------------------------------------------------------- buttons

    @Test fun tcN10_notificationHasTheTwoButtons() {
        Alarms.fireOne(ctx, store)
        assertEquals(listOf("آية تانية", "اسكت ساعة"), Env.awaitVerseNotification()!!.notification.actions.map { it.title.toString() })
    }

    @Test fun tcN11_anotherVerseReplacesThisOneAndTheScheduleStays() {
        val before = Alarms.fireOne(ctx, store)
        press("آية تانية")
        assertTrue(Env.waitUntil { Env.state().lastVerse != before.lastVerse })
        val st = Env.state()
        assertTrue("the new verse should show", Env.waitUntil { title() == label(st.lastVerse!!) })
        assertEquals(before.lastFire, st.lastFire)
        assertEquals(1, Env.notifications().count { it.id == 1 })
    }

    @Test fun tcN12_anotherVerseIsANotificationInCardModeToo() {
        Notifier.showVerse(ctx, "94:5")
        Env.setState { it.display = "popup" }
        press("آية تانية")
        assertTrue(Env.waitUntil { Env.state().lastVerse != null })
        assertTrue(Env.waitUntil { title() == label(Env.state().lastVerse!!) })
    }

    @Test fun tcN13_snoozeHidesTheVerseAndMovesTheAlarm() {
        Env.setState { it.settings = it.settings.copy(intervalMinutes = 5, quietEnabled = false) }
        Alarms.fireOne(ctx, store)
        press("اسكت ساعة")
        assertTrue(Env.waitUntil { Env.state().snoozeUntil != null })
        assertTrue(Env.waitUntil { Env.verseNotification() == null })
        val st = Env.state()
        assertTrue(Snooze.active(Env.now(), st.snoozeUntil))
        val next = Alarms.scheduleNext(ctx, st)!!
        assertTrue("next is $next", Duration.between(Env.now(), next).toMinutes() in 58..60)
        assertTrue(Env.waitUntil(3000) { Env.hasAlarm() })
    }

    @Test fun tcN14_anOldAlarmDuringTheSnoozeShowsNothing() {
        Alarms.snooze(ctx, store)
        ctx.sendBroadcast(Intent(ctx, AlarmReceiver::class.java))
        Thread.sleep(3000)
        assertNull(Env.verseNotification())
        assertNull(Env.state().lastFire)
        assertTrue(Env.hasAlarm())
    }

    @Test fun tcN15_snoozeKeepsTheVerseOfAWaitingCard() {
        val id = store.catalog.verses[3].id
        Env.setState { it.pendingPopup = id; it.pendingUntil = Env.now().plusMinutes(15) }
        Alarms.snooze(ctx, store)
        val st = Env.state()
        assertNull(st.pendingPopup)
        assertEquals(id, st.bag.first())
    }

    @Test fun tcN16_snoozeWhileMessagesAreOffDoesNothing() {
        Env.setState { it.active = false }
        assertNull(Alarms.snooze(ctx, store))
        assertNull(Env.state().snoozeUntil)
        assertFalse(Env.hasAlarm())
    }

    // ---------------------------------------------------------------- loved

    @Test fun tcN20_lovedVerseIsPickedMoreOften() {
        val id = store.catalog.verses[5].id
        val st = Env.setState { it.loved.add(id) }
        val round = List(store.active(st).size + 2) { store.pickNext(st) }
        assertEquals(3, round.count { it == id })
        assertTrue(st.bag.isEmpty())
    }

    // ---------------------------------------------------------------- widget

    /** The widget inflated like a home screen does, laid out at w×h dp. */
    private fun render(id: String?, w: Int, h: Int): View {
        val o = Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
        }
        val rv = VerseWidget.views(ctx, id, o)
        lateinit var v: View
        Env.inst.runOnMainSync {
            val d = ctx.resources.displayMetrics.density
            v = rv.apply(ctx, FrameLayout(ctx))
            val (pw, ph) = (w * d).toInt() to (h * d).toInt()
            v.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, pw, ph)
        }
        return v
    }

    @Test fun tcW01_everyVerseFitsEverySize() {
        for ((w, h) in listOf(180 to 80, 250 to 110, 380 to 220)) for (e in store.catalog.verses) {
            val v = render(e.id, w, h)
            val img = v.findViewById<ImageView>(R.id.widget_verse)
            assertNotNull("${e.id} at $w×$h", img.drawable)
            assertTrue("${e.id} at $w×$h has no room", img.width > 0 && img.height > 0)
            assertEquals(Quran.get(ctx).text(VerseRef.parse(e.id)), img.contentDescription.toString())
            assertTrue(v.findViewById<TextView>(R.id.widget_label).text.endsWith(label(e.id)))
        }
    }

    @Test fun tcW02_theVerseIsReallyDrawn() {
        val b = VerseWidget.verseBitmap(ctx, Quran.get(ctx).text(VerseRef.parse("94:5")), 600, 240)
        val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        assertTrue(px.count { it != 0 } > 500)
        for (x in 0 until b.width) { // nothing cut off at the top or bottom edge
            assertEquals(0, b.getPixel(x, 0)); assertEquals(0, b.getPixel(x, b.height - 1))
        }
    }

    @Test fun tcW03_noVersesOn() {
        val v = render(null, 250, 110)
        assertEquals("رسايل", v.findViewById<TextView>(R.id.widget_label).text.toString())
    }

    @Test fun tcW04_widgetFollowsTheLastVerseAndDropsARemovedOne() {
        val st = Alarms.fireOne(ctx, store)
        assertEquals(st.lastVerse, store.current(st))
        io.github.ahmedkirak.rasayel.core.Merge.remove(store.catalog, st.user, st.lastVerse!!)
        assertNotEquals(st.lastVerse, store.current(st))
        assertTrue(store.current(st) in store.active(st))
    }

    @Test fun tcW05_theWidgetIsOffered() {
        val mine = AppWidgetManager.getInstance(ctx).installedProviders.filter { it.provider.packageName == ctx.packageName }
        assertEquals(1, mine.size)
    }
}
