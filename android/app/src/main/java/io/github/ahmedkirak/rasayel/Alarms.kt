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

object Alarms {
    private const val WINDOW_MS = 10 * 60 * 1000L

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Book exactly one alarm: the next notification time. Inexact (10-minute window), no special permission. */
    fun scheduleNext(ctx: Context, st: AppState = Store(ctx).load()): LocalDateTime? {
        val am = ctx.getSystemService(AlarmManager::class.java)
        if (!st.active) { // switched off: no alarm at all
            am.cancel(pending(ctx))
            return null
        }
        val next = Schedule.nextFire(LocalDateTime.now(), st.settings, st.lastFire)
        val ms = next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (canExact(ctx)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, ms, pending(ctx))
        } else {
            am.setWindow(AlarmManager.RTC_WAKEUP, ms, WINDOW_MS, pending(ctx))
        }
        return next
    }

    /** Exact alarms need the user's OK on Android 12+ ("Alarms & reminders"). Without it: ±10 min. */
    fun canExact(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 31 || ctx.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Show one verse the way the user chose: a pop-up if the phone is in use and allowed, else a notification. */
    fun deliver(ctx: Context, st: AppState, id: String): String {
        if (st.display == "popup") {
            val why = when {
                !Popup.allowed(ctx) -> "مفيش إذن Pop-up"
                !Popup.canShow(ctx) -> "الموبايل مقفول"
                Popup.show(ctx, id, st.theme, st.popupSeconds) -> return "Pop-up"
                else -> "الـ Pop-up فشل"
            }
            if (!st.popupFallback) {
                st.bag.add(0, id) // not shown: keep it for next time
                return "اتخطّت ($why)"
            }
            Notifier.showVerse(ctx, id)
            return "نوتفكيشن ($why)"
        }
        Notifier.showVerse(ctx, id)
        return if (Notifier.enabled(ctx)) "نوتفكيشن" else "اتمنعت: النوتفكيشن مقفولة للأبلكيشن"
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

/** Fires on the booked alarm: show a verse, then book the next one. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val res = goAsync()
        Thread {
            try {
                val store = Store(ctx)
                val st = store.load()
                if (!st.active) return@Thread // a stale alarm after switching off
                val id = store.pickNext(st)
                Alarms.log(st, if (id == null) "مفيش آيات شغالة" else "${Alarms.deliver(ctx, st, id)} · $id")
                st.lastFire = LocalDateTime.now()
                Alarms.scheduleNext(ctx, st)?.let { next ->
                    Alarms.log(st, "الجاية %02d:%02d %s".format(next.hour, next.minute, if (Alarms.canExact(ctx)) "(بالظبط)" else "(ممكن تتأخر لحد 10 د)"))
                }
                store.save(st)
            } finally {
                res.finish()
            }
        }.start()
    }
}

/** Reboot, app update, clock or timezone change: alarms are gone or stale, book again. */
class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val res = goAsync()
        Thread {
            try {
                val store = Store(ctx)
                val st = store.load()
                if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
                    // New verses that came with this update: they're already on; just tell the user once.
                    val fresh = Merge.new(store.catalog, st.user)
                    Notifier.showNewVerses(ctx, fresh.size)
                }
                Alarms.scheduleNext(ctx, st)
            } finally {
                res.finish()
            }
        }.start()
    }
}
