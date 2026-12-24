package io.github.ahmedkirak.rasayel

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.app.KeyguardManager
import android.content.Context
import android.content.res.ColorStateList
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.RippleDrawable
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.text.TextUtils
import android.util.Log
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.animation.DecelerateInterpolator
import android.view.animation.AccelerateInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import io.github.ahmedkirak.rasayel.core.VerseRef
import kotlin.math.abs

/**
 * A card that slides in from the side over whatever the user is doing, stays a few seconds (user's choice),
 * and slides away. Tap it, or swipe it sideways, to hide it. Under the verse are the notification's two
 * buttons, and beside the surah's name the «دي لمستني» heart. The time to hide starts over after a touch.
 * Needs "Display over other apps"; only used while the phone is unlocked and in use.
 */
object Popup {
    private val main = Handler(Looper.getMainLooper())
    private val worker = java.util.concurrent.Executors.newSingleThreadExecutor() // taps are done in order
    internal var current: View? = null // main thread only
        private set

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
        val store = Store(app)
        val st = store.load()
        // no heart on a verse that isn't in the list (any more): it wouldn't come
        val loved = if (id in store.active(st)) id in st.loved else null
        if (Looper.myLooper() == Looper.getMainLooper()) return attach(app, id, label, text, loved, theme, seconds * 1000L)
        val done = java.util.concurrent.CountDownLatch(1)
        val ok = java.util.concurrent.atomic.AtomicBoolean(false)
        // Whoever claims this first decides: the UI thread (shows the card) or the timeout (gives up).
        // So a late UI thread can't show the card after we already reported failure (and sent a notification).
        val claimed = java.util.concurrent.atomic.AtomicBoolean(false)
        val job = Runnable {
            if (claimed.compareAndSet(false, true)) {
                try { ok.set(attach(app, id, label, text, loved, theme, seconds * 1000L)) } finally { done.countDown() }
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

    /** What a button does, off the main thread (it reads and writes state.json). */
    private fun work(what: () -> Unit) {
        worker.execute { runCatching(what).onFailure { Log.e("Rasayel", "card button failed", it) } }
    }

    /**
     * The card's window. Swiping works from anywhere, the buttons included: a sideways move takes
     * the touch away from the button under it. [onHold] is called with true while a finger is down.
     */
    private class Root(ctx: Context, private val onHold: (Boolean) -> Unit) : FrameLayout(ctx) {
        private val slop = ViewConfiguration.get(ctx).scaledTouchSlop
        var downX = 0f
            private set

        override fun dispatchTouchEvent(e: MotionEvent): Boolean {
            if (e.actionMasked == MotionEvent.ACTION_DOWN) { downX = e.rawX; onHold(true) }
            val used = super.dispatchTouchEvent(e)
            if (e.actionMasked == MotionEvent.ACTION_UP || e.actionMasked == MotionEvent.ACTION_CANCEL) onHold(false)
            return used
        }

        override fun onInterceptTouchEvent(e: MotionEvent) =
            e.actionMasked == MotionEvent.ACTION_MOVE && abs(e.rawX - downX) > slop
    }

    private fun attach(ctx: Context, id: String, label: String, text: String, loved: Boolean?, theme: String, showMs: Long): Boolean {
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
            setPadding(p, dp(ctx, 4f).toInt(), p, dp(ctx, 4f).toInt())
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
            maxLines = 1
            ellipsize = TextUtils.TruncateAt.END
            layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
        })
        fun ripple() = RippleDrawable(ColorStateList.valueOf((accent and 0xFFFFFF) or 0x33000000), null,
            GradientDrawable().apply { cornerRadius = dp(ctx, 16f); setColor(accent) })
        if (loved != null) {
            var on: Boolean = loved
            header.addView(ImageView(ctx).apply {
                fun draw() {
                    setImageResource(if (on) R.drawable.ic_heart else R.drawable.ic_heart_outline)
                    isSelected = on // screen readers say it
                }
                draw()
                setColorFilter(gold)
                contentDescription = ctx.getString(R.string.action_love)
                val pad = dp(ctx, 10f).toInt()
                setPadding(pad, pad, pad, pad)
                background = ripple()
                setOnClickListener {
                    on = !on
                    draw()
                    val now = on
                    work { Store(ctx).setLoved(id, now) }
                }
            }, LinearLayout.LayoutParams(dp(ctx, 42f).toInt(), dp(ctx, 42f).toInt()).apply { marginEnd = -dp(ctx, 10f).toInt() })
        }
        card.addView(header, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 42f).toInt()))
        card.addView(TextView(ctx).apply {
            this.text = text
            setTextColor(fg)
            textSize = 20f
            typeface = runCatching { ctx.resources.getFont(R.font.amiri_quran) }.getOrDefault(Typeface.SERIF)
            setLineSpacing(0f, 1.25f)
            // Phone on its side, or a big system font: fewer lines, so the buttons stay on the screen.
            val room = ctx.resources.displayMetrics.heightPixels - dp(ctx, 40f + 24f + 8f + 42f + 1f + 46f + 24f)
            maxLines = (room / lineHeight).toInt().coerceIn(1, 6)
            ellipsize = TextUtils.TruncateAt.END
            textDirection = View.TEXT_DIRECTION_RTL
            setPadding(0, 0, 0, 0)
        })
        val buttons = LinearLayout(ctx).apply { orientation = LinearLayout.HORIZONTAL; layoutDirection = View.LAYOUT_DIRECTION_RTL }
        card.addView(View(ctx).apply { setBackgroundColor(stroke) }, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 1f).toInt()))
        card.addView(buttons, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(ctx, 46f).toInt()))

        // margin around the card so its shadow isn't clipped
        var hold: (Boolean) -> Unit = {}
        val root = Root(ctx) { hold(it) }.apply {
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
        var leaving = false
        fun dismiss(toRight: Boolean) {
            leaving = true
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

        fun hideLater() = main.postAtTime({ dismiss(true) }, root, SystemClock.uptimeMillis() + showMs)
        hold = { down ->
            main.removeCallbacksAndMessages(root)
            if (!down && !leaving) hideLater()
        }

        fun button(title: Int, action: () -> Unit) = buttons.addView(TextView(ctx).apply {
            setText(title)
            setTextColor(accent)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            maxLines = 1
            setAutoSizeTextTypeUniformWithConfiguration(10, 14, 1, TypedValue.COMPLEX_UNIT_SP) // big system font: still fits
            background = ripple()
            setOnClickListener {
                if (leaving) return@setOnClickListener
                dismiss(false)
                work(action)
            }
        }, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f))
        button(R.string.action_another) { Alarms.another(ctx, Store(ctx), card = true) }
        button(R.string.action_snooze) { Alarms.snooze(ctx, Store(ctx))?.let { Notifier.sayBackAt(ctx, it) } }

        var moved = false
        root.setOnTouchListener { v, e ->
            when (e.actionMasked) {
                MotionEvent.ACTION_DOWN -> moved = false
                MotionEvent.ACTION_MOVE -> {
                    val dx = e.rawX - root.downX
                    if (abs(dx) > ViewConfiguration.get(ctx).scaledTouchSlop) moved = true
                    v.translationX = dx
                    v.alpha = 1f - (abs(dx) / width).coerceIn(0f, 0.8f)
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val dx = e.rawX - root.downX
                    val tap = !moved && abs(dx) <= ViewConfiguration.get(ctx).scaledTouchSlop
                    moved = false
                    when {
                        abs(dx) > width / 4 -> dismiss(dx > 0)
                        tap && e.actionMasked == MotionEvent.ACTION_UP -> dismiss(true) // tap = hide
                        else -> v.animate().translationX(0f).alpha(1f).setDuration(200).setListener(null).start()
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
        hideLater()
        return true
    }
}
