package io.github.ahmedkirak.rasayel

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.ParcelFileDescriptor
import android.os.PowerManager
import android.service.notification.StatusBarNotification
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import java.io.File
import java.time.LocalDateTime

/**
 * Shared helpers for the on-device tests: a clean app state, shell commands (permissions,
 * screen, Doze, alarms) and polling. Tests run inside the app's own process.
 *
 * Never revoke a runtime permission or SCHEDULE_EXACT_ALARM here: Android kills the app
 * process for that, and the test run with it. Those cases live in .github/scripts/android-e2e.sh.
 */
object Env {
    val inst get() = InstrumentationRegistry.getInstrumentation()
    val ctx: Context get() = inst.targetContext
    val pkg: String get() = ctx.packageName
    val nm: NotificationManager get() = ctx.getSystemService(NotificationManager::class.java)
    private val pm get() = ctx.getSystemService(PowerManager::class.java)
    private val km get() = ctx.getSystemService(KeyguardManager::class.java)

    /**
     * Runs a shell command and returns its output. Gives up after [timeoutSec] with an error that
     * names the command, so a stuck command fails one test instead of hanging the whole run.
     */
    fun sh(cmd: String, timeoutSec: Long = 60): String {
        val pfd = inst.uiAutomation.executeShellCommand(cmd)
        val read = java.util.concurrent.FutureTask {
            ParcelFileDescriptor.AutoCloseInputStream(pfd).bufferedReader().use { it.readText() }
        }
        Thread(read, "sh").apply { isDaemon = true }.start()
        return try {
            read.get(timeoutSec, java.util.concurrent.TimeUnit.SECONDS)
        } catch (e: java.util.concurrent.TimeoutException) {
            android.util.Log.e("Rasayel", "shell command stuck after ${timeoutSec}s: $cmd")
            runCatching { pfd.close() }
            throw AssertionError("shell command did not finish in ${timeoutSec}s: $cmd")
        } catch (e: java.util.concurrent.ExecutionException) {
            throw e.cause ?: e
        }
    }

    private var deviceReady = false

    /** Once per run: no lock screen, screen stays on, exact alarms allowed, notifications allowed. */
    fun prepareDevice() {
        if (deviceReady) return
        sh("locksettings set-disabled true")
        sh("svc power stayon true")
        sh("appops set $pkg SCHEDULE_EXACT_ALARM allow")
        if (Build.VERSION.SDK_INT >= 33) sh("pm grant $pkg android.permission.POST_NOTIFICATIONS")
        deviceReady = true
    }

    /** Fresh state.json (first-install verses, original settings, see below), no notifications, no alarm, overlay allowed, screen on. */
    fun reset() {
        prepareDevice()
        screenOn()
        overlay(true)
        sh("dumpsys deviceidle unforce")
        File(ctx.filesDir, "state.json").delete()
        File(ctx.filesDir, "state.json.bad").delete()
        File(ctx.filesDir, "state.json.tmp").delete()
        // The tests were written for the original defaults (notification, every 2 hours, quiet hours on)
        // with the permissions screen already seen. A new install now starts differently
        // (AppState.newInstall); StoreTest and OnboardingTest check that on a deleted file.
        store().update {
            it.settings = io.github.ahmedkirak.rasayel.core.ScheduleSettings()
            it.display = "notification"
            it.popupFallback = true
            it.onboarded = true
        }
        ctx.getSharedPreferences("share", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        nm.cancelAll()
        // A real phone clears them a moment later; wait, so no test sees the last test's notification.
        check(waitUntil(10_000) { notifications().isEmpty() }) { "old notifications were not cleared" }
        Alarms.scheduleNext(ctx, AppState(active = false)) // cancels our alarm
    }

    fun store() = Store(ctx)
    fun state() = store().load()

    fun overlay(allowed: Boolean) {
        sh("appops set $pkg SYSTEM_ALERT_WINDOW ${if (allowed) "allow" else "deny"}")
        waitUntil(3000) { Popup.allowed(ctx) == allowed }
    }

    fun screenOff() {
        sh("input keyevent KEYCODE_SLEEP")
        check(waitUntil(5000) { !pm.isInteractive }) { "screen did not turn off" }
    }

    fun screenOn() {
        sh("input keyevent KEYCODE_WAKEUP")
        sh("wm dismiss-keyguard")
        check(waitUntil(5000) { pm.isInteractive && !km.isKeyguardLocked }) { "screen did not turn on / unlock" }
    }

    fun notifications(): List<StatusBarNotification> = nm.activeNotifications.toList()
    fun verseNotification(): StatusBarNotification? = notifications().firstOrNull { it.id == 1 }

    /** Waits for our verse notification: on a real phone the system posts it a moment after notify(). */
    fun awaitVerseNotification(timeoutMs: Long = 10_000): StatusBarNotification? {
        waitUntil(timeoutMs) { verseNotification() != null }
        return verseNotification()
    }

    /** Our pending alarm lines in `dumpsys alarm` (the "Alarm{...}" entries, not the stats). */
    fun alarmLines(): List<String> = sh("dumpsys alarm").lines().filter { "Alarm{" in it && pkg in it }
    fun hasAlarm() = alarmLines().isNotEmpty()

    /** Generous default: a cold, busy emulator can take a while. */
    fun waitUntil(timeoutMs: Long = 30_000, cond: () -> Boolean): Boolean {
        val end = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < end) {
            if (runCatching(cond).getOrDefault(false)) return true
            Thread.sleep(150)
        }
        return runCatching(cond).getOrDefault(false)
    }

    /** Write a state the way a test needs it (on top of a fresh one). */
    fun setState(block: (AppState) -> Unit): AppState = store().update(block)

    fun now(): LocalDateTime = LocalDateTime.now()

    /** Pop-ups stay up for popupSeconds; tests use 2 s and wait them out so later UI tests aren't covered. */
    fun waitPopupGone() = Thread.sleep(2_800)
}

/** A log line without its "HH:MM:SS  " time prefix. */
val String.msg: String get() = substringAfter("  ")

/** Put first in a rule chain: resets the app before the activity (if any) starts. */
class ResetRule : TestRule {
    override fun apply(base: Statement, description: Description) = object : Statement() {
        override fun evaluate() {
            // One stuck test must fail on its own, not hang the whole run, so the reset before it
            // counts toward its time limit too (Env.sh also gives up on a stuck command).
            val withReset = object : Statement() {
                override fun evaluate() {
                    Env.reset()
                    base.evaluate()
                }
            }
            val limited = org.junit.internal.runners.statements.FailOnTimeout.builder()
                .withTimeout(4, java.util.concurrent.TimeUnit.MINUTES).build(withReset)
            try { limited.evaluate() } finally { runCatching { Env.screenOn() } }
        }
    }
}
