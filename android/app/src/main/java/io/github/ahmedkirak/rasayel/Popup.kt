package io.github.ahmedkirak.rasayel

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.KeyguardManager
import android.content.Context
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import io.github.ahmedkirak.rasayel.core.VerseRef
import kotlin.math.abs

/**
 * A card that slides in from the side over whatever the user is doing, stays a few seconds (user's choice),
 * and slides away. Tap it, or swipe it sideways, to hide it.
 * Needs "Display over other apps"; only used while the phone is unlocked and in use.
 */
object Popup {
    private val main = Handler(Looper.getMainLooper())
    private var current: View? = null

    fun allowed(ctx: Context) = Settings.canDrawOverlays(ctx)

    fun canShow(ctx: Context): Boolean {
        val pm = ctx.getSystemService(PowerManager::class.java)
        val km = ctx.getSystemService(KeyguardManager::class.java)
        return allowed(ctx) && pm.isInteractive && !km.isKeyguardLocked
    }

    /** Returns true if the card is on screen. Safe to call from any thread (waits up to 3 s for the UI thread). */
    fun show(ctx: Context, id: String, theme: String, seconds: Int = 10): Boolean {
        val app = ctx.applicationContext
        val q = Quran.get(app)
        val ref = VerseRef.parse(id)
        val label = q.label(ref)
        val text = q.text(ref)
        if (Looper.myLooper() == Looper.getMainLooper()) return attach(app, id, label, text, theme, seconds * 1000L)
        val done = java.util.concurrent.CountDownLatch(1)
        val ok = java.util.concurrent.atomic.AtomicBoolean(false)
        // Whoever claims this first decides: the UI thread (shows the card) or the timeout (gives up).
        // So a late UI thread can't show the card after we already reported failure (and sent a notification).
        val claimed = java.util.concurrent.atomic.AtomicBoolean(false)
        val job = Runnable {
            if (claimed.compareAndSet(false, true)) {
                try { ok.set(attach(app, id, label, text, theme, seconds * 1000L)) } finally { done.countDown() }
            }
        }
        main.post(job)
        if (!done.await(3, java.util.concurrent.TimeUnit.SECONDS)) {
            if (claimed.compareAndSet(false, true)) {
                main.removeCallbacks(job)
                return false
            }
            done.await() // the UI thread is attaching right now: wait for its answer
        }
        return ok.get()
    }

    private fun dp(ctx: Context, v: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v, ctx.resources.displayMetrics)

    @Suppress("UNUSED_PARAMETER")
    private fun attach(ctx: Context, id: String, label: String, text: String, theme: String, showMs: Long): Boolean {
        val wm = ctx.getSystemService(WindowManager::class.java)
        current?.let { runCatching { wm.removeView(it) } }

        val sysDark = (ctx.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        val dark = when (theme) { "light" -> false; "dark" -> true; else -> sysDark }
        val bg = if (dark) 0xFF1C2320.toInt() else 0xFFFFFFFF.toInt()
        val fg = if (dark) 0xFFECEAE4.toInt() else 0xFF1C1B18.toInt()
        val accent = if (dark) 0xFF74D6B1.toInt() else 0xFF0F6B53.toInt()
        val gold = if (dark) 0xFFE3BD62.toInt() else 0xFFB8892E.toInt()
        val stroke = if (dark) 0xFF2E3834.toInt() else 0xFFE6E0D3.toInt()

        val card = LinearLayout(ctx).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            val p = dp(ctx, 18f).toInt()
            setPadding(p, dp(ctx, 14f).toInt(), p, dp(ctx, 16f).toInt())
            background = GradientDrawable().apply {
                cornerRadius = dp(ctx, 24f)
                setColor(bg)
                setStroke(dp(ctx, 1f).toInt(), stroke)
            }
            elevation = dp(ctx, 10f)
        }
        val header = LinearLayout(ctx).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        header.addView(View(ctx).apply {
            background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(gold) }
            layoutParams = LinearLayout.LayoutParams(dp(ctx, 8f).toInt(), dp(ctx, 8f).toInt()).apply {
                marginEnd = dp(ctx, 8f).toInt()
            }
        })
        header.addView(TextView(ctx).apply {
            this.text = "رسايل · $label"
            setTextColor(accent)
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
        })
        card.addView(header)
        card.addView(TextView(ctx).apply {
            this.text = text
            setTextColor(fg)
            textSize = 20f
            typeface = runCatching { ctx.resources.getFont(R.font.amiri_quran) }.getOrDefault(Typeface.SERIF)
            setLineSpacing(0f, 1.25f)
            maxLines = 6
            ellipsize = TextUtils.TruncateAt.END
            textDirection = View.TEXT_DIRECTION_RTL
            setPadding(0, dp(ctx, 6f).toInt(), 0, 0)
        })

        // margin around the card so its shadow isn't clipped
        val root = FrameLayout(ctx).apply {
            val m = dp(ctx, 12f).toInt()
            setPadding(m, m, m, m)
            clipToPadding = false
            addView(card, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT))
        }

        val lp = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP
            y = dp(ctx, 40f).toInt()
        }

        val width = ctx.resources.displayMetrics.widthPixels.toFloat()
        fun dismiss(toRight: Boolean) {
            main.removeCallbacksAndMessages(root)
            root.animate().translationX(if (toRight) width else -width).alpha(0f).setDuration(260)
                .setInterpolator(AccelerateInterpolator())
                .setListener(object : AnimatorListenerAdapter() {
                    override fun onAnimationEnd(animation: Animator) {
                        runCatching { wm.removeView(root) }
                        if (current === root) current = null
                    }
                }).start()
        }

        val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        var downX = 0f
        var moved = false
        root.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> { downX = e.rawX; moved = false; main.removeCallbacksAndMessages(root) }
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - downX
                    if (abs(dx) > slop) moved = true
                    v.translationX = dx
                    v.alpha = 1f - (abs(dx) / width).coerceIn(0f, 0.8f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = e.rawX - downX
                    when {
                        abs(dx) > width / 4 -> dismiss(dx > 0)
                        !moved && e.actionMasked == MotionEvent.ACTION_UP -> dismiss(true) // tap = hide
                        else -> {
                            v.animate().translationX(0f).alpha(1f).setDuration(200).setListener(null).start()
                            main.postAtTime({ dismiss(true) }, root, android.os.SystemClock.uptimeMillis() + showMs)
                        }
                    }
                }
            }
            true
        }

        root.translationX = width // RTL: comes in from the right edge
        root.alpha = 0f
        if (runCatching { wm.addView(root, lp) }.isFailure) return false
        current = root
        root.animate().translationX(0f).alpha(1f).setDuration(420)
            .setInterpolator(DecelerateInterpolator(2.2f)).setListener(null).start()
        main.postAtTime({ dismiss(true) }, root, android.os.SystemClock.uptimeMillis() + showMs)
        return true
    }
}
