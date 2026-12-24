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
        assertEquals(listOf("آية تانية", "ذكّرني بعد ساعة"), Env.awaitVerseNotification()!!.notification.actions.map { it.title.toString() })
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
        press("ذكّرني بعد ساعة")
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

    @Test fun tcN17_theSameVerseComesBackAfterTheHour() {
        val id = Alarms.fireOne(ctx, store).lastVerse!!
        Alarms.snooze(ctx, store)
        Env.setState { it.snoozeUntil = Env.now().minusSeconds(5) } // the hour is over
        ctx.sendBroadcast(Intent(ctx, AlarmReceiver::class.java))
        assertTrue(Env.waitUntil { Env.state().snoozeUntil == null })
        assertEquals(id, Env.state().lastVerse)
        assertTrue(Env.waitUntil { title() == label(id) })
    }

    /** The two labels whole, not cut with "…", in a notification as narrow as a small phone's. */
    @Test fun tcN18_buttonLabelsFitASmallPhone() {
        Notifier.showVerse(ctx, "39:53")
        val n = Env.awaitVerseNotification()!!.notification
        val views = Notification.Builder.recoverBuilder(ctx, n).createBigContentView()
        lateinit var v: View
        Env.inst.runOnMainSync {
            v = views.apply(ctx, FrameLayout(ctx))
            layout(v, 300)
        }
        for (name in listOf("آية تانية", "ذكّرني بعد ساعة")) assertWhole(v, name)
    }

    private fun layout(v: View, dp: Int) {
        val w = (dp * ctx.resources.displayMetrics.density).toInt()
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    private fun find(v: View, text: String): TextView? = when {
        v is TextView && v.text.toString() == text -> v
        v is android.view.ViewGroup -> (0 until v.childCount).firstNotNullOfOrNull { find(v.getChildAt(it), text) }
        else -> null
    }

    private fun assertWhole(root: View, text: String) {
        val b = find(root, text)
        assertNotNull("no «$text»", b)
        val l = b!!.layout
        assertEquals("«$text» is on ${l.lineCount} lines", 1, l.lineCount)
        assertEquals("«$text» is cut", 0, l.getEllipsisCount(0))
        assertTrue("«$text» is wider than its button", l.getLineWidth(0) <= b.width - b.paddingLeft - b.paddingRight + 1)
    }

    // ---------------------------------------------------------------- the card's buttons

    private fun onMain(what: () -> Unit) = Env.inst.runOnMainSync(what)

    private fun card(id: String): View {
        assertTrue(Popup.show(ctx, id, "light", 20))
        lateinit var v: View
        assertTrue(Env.waitUntil(5000) { var ok = false; onMain { Popup.current?.let { v = it; ok = it.width > 0 } }; ok })
        return v
    }

    private fun noCard() = Env.waitUntil(5000) { var gone = false; onMain { gone = Popup.current == null }; gone }

    @Test fun tcC01_anotherVerseOnTheCard() {
        val id = store.catalog.verses.first().id
        Env.setState { it.display = "popup"; it.lastVerse = id; it.popupSeconds = 2 }
        val old = card(id)
        onMain { find(old, "آية تانية")!!.performClick() }
        assertTrue(Env.waitUntil { Env.state().lastVerse != id })
        assertTrue("the next card", Env.waitUntil(5000) { var new = false; onMain { new = Popup.current.let { it != null && it !== old } }; new })
        assertNull(Env.verseNotification())
        assertNull(Env.state().lastFire)
        Env.waitPopupGone()
    }

    @Test fun tcC02_remindMeInAnHourOnTheCard() {
        val v = card(store.catalog.verses.first().id)
        onMain { find(v, "ذكّرني بعد ساعة")!!.performClick() }
        assertTrue(Env.waitUntil { Env.state().snoozeUntil != null })
        assertTrue("the card should go", noCard())
    }

    @Test fun tcC03_heartOnTheCardMarksTheVerseAndTheCardStays() {
        val id = store.catalog.verses.first().id
        val v = card(id)
        val found = ArrayList<View>()
        onMain { v.findViewsWithText(found, "دي لمستني", View.FIND_VIEWS_WITH_CONTENT_DESCRIPTION); found.single().performClick() }
        assertTrue(Env.waitUntil { Env.state().loved == listOf(id) })
        onMain { assertTrue(found.single().isSelected); assertTrue(Popup.current === v); found.single().performClick() }
        assertTrue(Env.waitUntil { Env.state().loved.isEmpty() })
        onMain { find(v, "ذكّرني بعد ساعة")!!.performClick() } // closes it
        assertTrue(noCard())
    }

    @Test fun tcC04_theCardFitsASmallPhoneWithEveryVerse() {
        for (e in store.catalog.verses) {
            val v = card(e.id)
            onMain {
                layout(v, 320)
                assertWhole(v, "آية تانية"); assertWhole(v, "ذكّرني بعد ساعة")
                val verse = find(v, Quran.get(ctx).text(VerseRef.parse(e.id)))!!
                assertEquals("${e.id} is cut", 0, verse.layout.getEllipsisCount(verse.layout.lineCount - 1))
                val dp = v.measuredHeight / ctx.resources.displayMetrics.density
                assertTrue("${e.id}: card is $dp dp tall", dp < 330)
            }
        }
        onMain { find(Popup.current!!, "ذكّرني بعد ساعة")!!.performClick() }
        assertTrue(noCard())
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
