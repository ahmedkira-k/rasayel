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
import io.github.ahmedkirak.rasayel.core.Merge
import io.github.ahmedkirak.rasayel.core.Schedule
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
     * Book exactly one alarm: the next notification time. Exact if the user allowed it, else
     * inexact but still allowed to fire in Doze (Android may run it somewhat late).
     */
    fun scheduleNext(ctx: Context, st: AppState = Store(ctx).load()): LocalDateTime? {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!st.active) { // switched off: no alarm at all
            am.cancel(pending(ctx))
            return null
        }
        val next = Schedule.nextFire(LocalDateTime.now(), st.settings, st.lastFire)
        book(ctx, next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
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

    /** What happened to one verse: a line for the log, and whether to keep it for next time. */
    data class Delivery(val line: String, val requeue: Boolean = false)

    /** Show one verse the way the user chose: a pop-up if the phone is in use and allowed, else a notification. */
    fun deliver(ctx: Context, st: AppState, id: String): Delivery {
        if (st.display == "popup") {
            val why = when {
                !Popup.allowed(ctx) -> "مفيش إذن Pop-up"
                !Popup.canShow(ctx) -> "الموبايل مقفول"
                Popup.show(ctx, id, st.theme, st.popupSeconds) -> return Delivery("Pop-up")
                else -> "الـ Pop-up فشل"
            }
            if (!st.popupFallback) return Delivery("اتخطّت ($why)", requeue = true) // not shown: keep it for next time
            Notifier.showVerse(ctx, id)
            return Delivery("نوتفكيشن ($why)")
        }
        Notifier.showVerse(ctx, id)
        return Delivery(if (Notifier.enabled(ctx)) "نوتفكيشن" else "اتمنعت: النوتفكيشن مقفولة للأبلكيشن")
    }

    /**
     * Pick, show and log one verse. The pick and the log are each one short read-modify-write
     * under the state lock; the showing (up to a few seconds) happens outside it, so the
     * screen can still save. Only alarm-owned fields (bag, last verse/fire, log) are written.
     */
    fun fireOne(ctx: Context, store: Store, prefix: String = "", setLastFire: Boolean = true): AppState {
        var id: String? = null
        val picked = store.update { st -> id = store.pickNext(st) }
        val res = id?.let { deliver(ctx, picked, it) }
        return store.update { st ->
            val vid = id
            if (vid != null && res!!.requeue) st.bag.add(0, vid)
            log(st, if (vid == null) "${prefix}مفيش آيات شغالة" else "$prefix${res!!.line} · $vid")
            if (setLastFire) st.lastFire = LocalDateTime.now()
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

    fun enabled(ctx: Context) = allowed(ctx) && ctx.getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun openApp(ctx: Context, req: Int, fill: Intent.() -> Unit) = PendingIntent.getActivity(
        ctx, req, Intent(ctx, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            fill()
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun showVerse(ctx: Context, id: String) {
        if (!allowed(ctx)) return
        ensureChannels(ctx)
        val q = Quran.get(ctx)
        val ref = VerseRef.parse(id)
        val text = q.text(ref)
        val n = Notification.Builder(ctx, CH_VERSE)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(q.label(ref))
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setContentIntent(openApp(ctx, 10) { putExtra(EXTRA_VERSE, id) })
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

/** Fires on the booked alarm: show a verse, then book the next one. Never crashes, always books again. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val res = goAsync()
        Thread {
            try {
                val store = Store(ctx)
                if (!store.load().active) {
                    Alarms.scheduleNextSafely(ctx, null) // a stale alarm after switching off: cancels it
                    return@Thread
                }
                Alarms.fireOne(ctx, store)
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
                    // New verses that came with this update: they're already on; just tell the user once.
                    val fresh = Merge.new(store.catalog, st.user)
                    Notifier.showNewVerses(ctx, fresh.size)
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
