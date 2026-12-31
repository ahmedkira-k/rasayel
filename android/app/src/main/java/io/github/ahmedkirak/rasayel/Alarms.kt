package io.github.ahmedkirak.rasayel

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.app.Notification
import android.graphics.drawable.Icon
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.PopupRetry
import io.github.ahmedkirak.rasayel.core.Schedule
import io.github.ahmedkirak.rasayel.core.Snooze
import io.github.ahmedkirak.rasayel.core.VerseRef
import java.time.LocalDateTime
import java.time.ZoneId
import android.util.Log

object Alarms {
    private const val TAG = "Rasayel"

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /**
     * Book exactly one alarm: the next notification time, or sooner if a missed pop-up is being
     * retried. Exact if the user allowed it, else inexact but still allowed to fire in Doze
     * (Android may run it somewhat late). Returns the next regular message time.
     */
    fun scheduleNext(ctx: Context, st: AppState = Store(ctx).load()): LocalDateTime? {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!st.active) { // switched off: no alarm at all
            am.cancel(pending(ctx))
            return null
        }
        val now = LocalDateTime.now()
        val next = Snooze.nextFire(now, st.settings, st.lastFire, st.snoozeUntil)
        val until = st.pendingUntil
        val at = if (st.pendingPopup != null && until != null) minOf(next, PopupRetry.nextCheck(now, until)) else next
        book(ctx, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
        return next
    }

    private fun book(ctx: Context, ms: Long) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (canExact(ctx)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending(ctx))
                return
            } catch (e: SecurityException) { // permission taken back in between
                Log.w(TAG, "exact alarm refused, booking inexact", e)
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending(ctx))
    }

    /**
     * Last resort after an error: book the next alarm anyway, so one bad moment can't stop
     * the messages for good. Falls back to "in an hour" if even the schedule can't be worked out.
     */
    fun scheduleNextSafely(ctx: Context, st: AppState?): LocalDateTime? {
        try {
            return scheduleNext(ctx, st ?: Store(ctx).load())
        } catch (t: Throwable) {
            Log.e(TAG, "scheduleNext failed, booking a fallback alarm", t)
        }
        runCatching { book(ctx, System.currentTimeMillis() + 60 * 60 * 1000L) }
            .onFailure { Log.e(TAG, "fallback alarm failed", it) }
        return null
    }

    /** Exact alarms need the user's OK on Android 12+ ("Alarms & reminders"). Without it: ±10 min. */
    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /**
     * What happened to one verse: a line for the log, whether to keep it for next time, and
     * whether it was a pop-up held back only because the phone was locked (worth retrying).
     */
    data class Delivery(val line: String, val requeue: Boolean = false, val locked: Boolean = false)

    /**
     * A pop-up that can't be shown: a notification instead. Only a locked phone asks the user's
     * "if the phone is locked" choice, which may keep the verse for next time instead. No overlay
     * permission, or a pop-up that failed, always gets a notification, as Settings promises.
     */
    private fun fallback(ctx: Context, st: AppState, id: String, why: String, locked: Boolean): Delivery {
        if (locked && !st.popupFallback) return Delivery("اتخطّت ($why)", requeue = true) // not shown: keep it for next time
        Notifier.showVerse(ctx, id)
        return Delivery("إشعار ($why)")
    }

    /** Show one verse the way the user chose: a pop-up if the phone is in use and allowed, else a notification. */
    fun deliver(ctx: Context, st: AppState, id: String): Delivery {
        if (st.display == "popup") {
            val why = when {
                !Popup.allowed(ctx) -> "مفيش إذن الظهور فوق التطبيقات"
                !Popup.canShow(ctx) -> return Delivery("الموبايل مقفول", locked = true)
                Popup.show(ctx, id, st.theme, st.popupSeconds) -> return Delivery("كارت")
                else -> "الكارت فشل"
            }
            return fallback(ctx, st, id, why, locked = false)
        }
        Notifier.showVerse(ctx, id)
        return Delivery(if (Notifier.enabled(ctx)) "إشعار" else "اتمنعت: الإشعارات مقفولة للأبلكيشن")
    }

    /**
     * Pick, show and log one verse. The pick and the log are each one short read-modify-write
     * under the state lock; the showing (up to a few seconds) happens outside it, so the
     * screen can still save. Only alarm-owned fields (bag, last verse/fire, log) are written.
     */
    fun fireOne(ctx: Context, store: Store, prefix: String = "", setLastFire: Boolean = true): AppState {
        var id: String? = null
        val picked = store.update { st -> id = store.pickNext(st) }
        val now = LocalDateTime.now()
        var res = id?.let { deliver(ctx, picked, it) }
        // Locked phone: retry for a while if there's room before the next message, else fall back now.
        val nextRegular = Schedule.nextFire(now, picked.settings, if (setLastFire) now else picked.lastFire)
        val until = PopupRetry.until(now, picked.settings, nextRegular)
        val retry = res?.locked == true && PopupRetry.worthIt(now, until)
        if (res?.locked == true && !retry) res = fallback(ctx, picked, id!!, res!!.line, locked = true)
        val after = store.update { st ->
            val vid = id
            if (vid != null && res!!.requeue) st.bag.add(0, vid)
            if (retry) {
                st.pendingPopup = vid
                st.pendingUntil = until
            }
            log(st, when {
                vid == null -> "${prefix}مفيش آيات شغالة"
                retry -> "$prefix${res!!.line}، هحاول تاني لحد %02d:%02d · $vid".format(until.hour, until.minute)
                else -> "$prefix${res!!.line} · $vid"
            })
            if (setLastFire) {
                st.lastFire = now
                st.snoozeUntil = null // its message is this one
            }
        }
        VerseWidget.refresh(ctx)
        return after
    }

    /**
     * «آية تانية»: the next verse takes this one's place, where the user pressed it: on the
     * notification, or on the card ([card]). The schedule doesn't move.
     */
    fun another(ctx: Context, store: Store, card: Boolean = false) {
        var id: String? = null
        val after = store.update { st ->
            id = store.pickNext(st)
            log(st, id?.let { "آية تانية · $it" } ?: "مفيش آيات شغالة")
        }
        val vid = id
        when {
            vid == null -> Notifier.cancelVerse(ctx)
            card && Popup.show(ctx, vid, after.theme, after.popupSeconds) -> Unit
            else -> Notifier.showVerse(ctx, vid, quiet = true)
        }
        VerseWidget.refresh(ctx)
    }

    /**
     * «ذكّرني بعد ساعة»: nothing for an hour, then this verse again, and the schedule carries on.
     * Returns when it comes back, null if messages are off.
     */
    fun snooze(ctx: Context, store: Store): LocalDateTime? {
        Notifier.cancelVerse(ctx)
        val until = Snooze.until(LocalDateTime.now())
        val st = store.update { st ->
            if (!st.active) return@update
            st.snoozeUntil = until
            // a card still waiting for an unlock is the last verse too: once is enough
            listOfNotNull(st.pendingPopup, st.lastVerse).distinct().forEach { if (st.bag.firstOrNull() != it) st.bag.add(0, it) }
            st.pendingPopup = null
            st.pendingUntil = null
            log(st, "متأجّلة لحد %02d:%02d".format(until.hour, until.minute))
        }
        val next = scheduleNextSafely(ctx, st)
        return if (st.active) next ?: until else null
    }

    /**
     * One check on a pop-up that was missed because the phone was locked: show it if the phone
     * is open now, wait for the next check if there's still time, else fall back as usual.
     */
    fun retryPopup(ctx: Context, store: Store) {
        val st = store.load()
        val id = st.pendingPopup ?: return
        val until = st.pendingUntil
        val now = LocalDateTime.now()
        var keep = false
        val res: Delivery? = when {
            // Stale (app was off, or the phone was off long past the window) or no longer wanted.
            until == null || now.isAfter(until.plusMinutes(10)) || id !in store.active(st) -> null
            st.display != "popup" -> { Notifier.showVerse(ctx, id); Delivery("إشعار (متأخر)") }
            Popup.canShow(ctx) && Popup.show(ctx, id, st.theme, st.popupSeconds) -> Delivery("كارت (بعد ما الموبايل اتفتح)")
            Popup.allowed(ctx) && PopupRetry.open(now, until) -> { keep = true; null }
            else -> Popup.allowed(ctx).let { locked ->
                fallback(ctx, st, id, if (locked) "الموبايل فضل مقفول" else "مفيش إذن الظهور فوق التطبيقات", locked)
            }
        }
        if (keep) return
        store.update { s ->
            if (s.pendingPopup != id) return@update // replaced meanwhile
            s.pendingPopup = null
            s.pendingUntil = null
            if (res == null) return@update
            if (res.requeue) s.bag.add(0, id)
            log(s, "${res.line} · $id")
        }
    }

    /** Short history shown in Settings, so a missed message can be explained. */
    fun log(st: AppState, line: String) {
        val t = LocalDateTime.now()
        st.log.add(0, "%02d:%02d:%02d  %s".format(t.hour, t.minute, t.second, line))
        while (st.log.size > 20) st.log.removeAt(st.log.size - 1)
    }
}

object Notifier {
    const val CH_VERSE = "verse"
    const val CH_NEWS = "news"
    const val EXTRA_VERSE = "verse_id"
    const val EXTRA_SHOW_NEW = "show_new"

    fun ensureChannels(ctx: Context) {
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CH_VERSE, ctx.getString(R.string.channel_verse), NotificationManager.IMPORTANCE_DEFAULT))
        nm.createNotificationChannel(NotificationChannel(CH_NEWS, ctx.getString(R.string.channel_news), NotificationManager.IMPORTANCE_LOW))
    }

    private fun allowed(ctx: Context) = Build.VERSION.SDK_INT < 33 ||
        ctx.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** Verse notifications can actually show: permission given, app not blocked, verse channel not off. */
    fun enabled(ctx: Context): Boolean {
        if (!allowed(ctx)) return false
        val nm = ctx.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return false
        val ch = nm.getNotificationChannel(CH_VERSE) ?: return true // not made yet: made on first use
        return ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    private fun openApp(ctx: Context, req: Int, fill: Intent.() -> Unit) = PendingIntent.getActivity(
        ctx, req, Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            fill()
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    private fun action(ctx: Context, req: Int, action: String, title: Int) = Notification.Action.Builder(
        Icon.createWithResource(ctx, R.drawable.ic_notification), ctx.getString(title),
        PendingIntent.getBroadcast(
            ctx, req, Intent(ctx, VerseActionReceiver::class.java).setAction(action),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        ),
    ).build()

    /** A short word that the button worked, and when the verse comes back. Any thread. */
    fun sayBackAt(ctx: Context, at: LocalDateTime) {
        val msg = ctx.getString(R.string.snoozed_until, fmt12("%02d:%02d".format(at.hour, at.minute)))
        Handler(Looper.getMainLooper()).post { Toast.makeText(ctx.applicationContext, msg, Toast.LENGTH_LONG).show() }
    }

    fun cancelVerse(ctx: Context) = ctx.getSystemService(NotificationManager::class.java).cancel(1)

    /** [quiet]: replaces the verse on show without a sound (the user just asked for it). */
    fun showVerse(ctx: Context, id: String, quiet: Boolean = false) {
        if (!allowed(ctx)) return
        ensureChannels(ctx)
        val q = Quran.get(ctx)
        val ref = VerseRef.parse(id)
        val text = SystemFont.verse(q.text(ref)) // the notification is drawn with the phone's font
        val n = Notification.Builder(ctx, CH_VERSE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(q.label(ref))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openApp(ctx, 10) { putExtra(EXTRA_VERSE, id) })
            .addAction(action(ctx, 20, VerseActionReceiver.ANOTHER, R.string.action_another))
            .addAction(action(ctx, 21, VerseActionReceiver.SNOOZE, R.string.action_snooze))
            .setOnlyAlertOnce(quiet)
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(1, n)
    }

    fun showNewVerses(ctx: Context, count: Int) {
        if (!allowed(ctx) || count <= 0) return
        ensureChannels(ctx)
        val n = Notification.Builder(ctx, CH_NEWS)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(ctx.getString(R.string.new_verses_title, count))
            .setContentText(ctx.getString(R.string.new_verses_body))
            .setStyle(Notification.BigTextStyle().bigText(ctx.getString(R.string.new_verses_body)))
            .setContentIntent(openApp(ctx, 11) { putExtra(EXTRA_SHOW_NEW, true) })
            .setAutoCancel(true)
            .build()
        ctx.getSystemService(NotificationManager::class.java).notify(2, n)
    }
}

/** The two buttons on the verse notification. They work without opening the app. */
class VerseActionReceiver : BroadcastReceiver() {
    companion object {
        const val ANOTHER = "app.rasayel.action.ANOTHER"
        const val SNOOZE = "app.rasayel.action.SNOOZE"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action
        if (action != ANOTHER && action != SNOOZE) return
        val res = goAsync()
        Thread {
            try {
                val store = Store(ctx)
                if (action == ANOTHER) Alarms.another(ctx, store)
                else Alarms.snooze(ctx, store)?.let { Notifier.sayBackAt(ctx, it) }
            } catch (t: Throwable) {
                Log.e("Rasayel", "notification button failed", t)
            } finally {
                res.finish()
            }
        }.start()
    }
}

/** Fires on the booked alarm: show a verse, then book the next one. Never crashes, always books again. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val res = goAsync()
        Thread {
            try {
                val store = Store(ctx)
                val st0 = store.load()
                if (!st0.active) {
                    if (st0.pendingPopup != null) store.update { it.pendingPopup = null; it.pendingUntil = null }
                    Alarms.scheduleNextSafely(ctx, null) // a stale alarm after switching off: cancels it
                    return@Thread
                }
                if (Snooze.active(LocalDateTime.now(), st0.snoozeUntil)) { // an alarm booked before «ذكّرني بعد ساعة»
                    Alarms.scheduleNextSafely(ctx, null)
                    return@Thread
                }
                // This alarm may be a pop-up retry, a regular message, or (after a settings change) both.
                if (st0.pendingPopup != null) Alarms.retryPopup(ctx, store)
                if (st0.pendingPopup == null || Schedule.isDue(LocalDateTime.now(), st0.settings, st0.lastFire)) {
                    Alarms.fireOne(ctx, store)
                }
                store.update { st -> // re-read: the user may have changed settings or switched off meanwhile
                    Alarms.scheduleNext(ctx, st)?.let { next ->
                        Alarms.log(st, "الجاية %02d:%02d %s".format(next.hour, next.minute,
                            if (Alarms.canExact(ctx)) "(بالظبط)" else "(تقريبًا، أندرويد ممكن يأخّرها)"))
                    }
                }
            } catch (t: Throwable) {
                Log.e("Rasayel", "alarm failed", t)
                runCatching { Store(ctx).update { Alarms.log(it, "خطأ: ${t.javaClass.simpleName}") } }
                Alarms.scheduleNextSafely(ctx, null)
            } finally {
                res.finish()
            }
        }.start()
    }
}

/** Reboot, app update, clock or timezone change: alarms are gone or stale, book again. */
class RescheduleReceiver : BroadcastReceiver() {
    private val actions = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED", // API 31 constant
    )

    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action !in actions) return
        val res = goAsync()
        Thread {
            var st: AppState? = null
            try {
                val store = Store(ctx)
                st = store.load()
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    // New verses that came with this update: they're already on; tell the user once
                    // per catalog version (the "new" badges in the app stay until it's opened).
                    val version = store.catalog.version
                    var fresh = 0
                    st = store.update { s ->
                        if (s.announcedCatalogVersion < version) fresh = Merge.new(store.catalog, s.user).size
                        s.announcedCatalogVersion = version
                    }
                    Notifier.showNewVerses(ctx, fresh)
                }
            } catch (t: Throwable) {
                Log.e("Rasayel", "reschedule failed", t)
            } finally {
                try {
                    Alarms.scheduleNextSafely(ctx, st)
                } finally {
                    res.finish()
                }
            }
        }.start()
    }
}
