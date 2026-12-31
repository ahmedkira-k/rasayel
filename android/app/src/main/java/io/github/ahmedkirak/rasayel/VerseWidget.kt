package io.github.ahmedkirak.rasayel

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.text.TextUtils
import android.util.Log
import android.widget.RemoteViews
import io.github.ahmedkirak.rasayel.core.VerseRef

/**
 * Home screen widget: the last verse that came, changing with every message. Tap opens the verse.
 *
 * The verse is drawn into a picture because launchers ignore an app's own fonts in a widget's
 * text, and Quran text is always in the Amiri Quran font. The picture is white on transparent
 * and the layout tints it, so light and dark follow the phone without drawing it again.
 */
class VerseWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) = background(ctx, ids)

    /** Resized (or the screen turned): the text is fitted to the new size. */
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, options: Bundle) =
        background(ctx, intArrayOf(id))

    /** Loading the Quran text takes a moment on a cold start: off the main thread. */
    private fun background(ctx: Context, ids: IntArray) {
        val res: PendingResult? = goAsync()
        Thread {
            try { draw(ctx, ids) } finally { res?.finish() }
        }.start()
    }

    companion object {
        private const val MAX_SP = 26f
        private const val MIN_SP = 14f

        /** Redraw every widget on the home screen. Costs nothing when there is none; never throws. */
        fun refresh(ctx: Context) {
            runCatching {
                val ids = AppWidgetManager.getInstance(ctx).getAppWidgetIds(ComponentName(ctx, VerseWidget::class.java))
                if (ids.isNotEmpty()) draw(ctx, ids)
            }.onFailure { Log.e("Rasayel", "widget refresh failed", it) }
        }

        fun refreshAsync(ctx: Context) {
            val app = ctx.applicationContext
            Thread { refresh(app) }.start()
        }

        private fun draw(ctx: Context, ids: IntArray) {
            // One at a time, each reading the state itself: the last one to draw has the newest verse.
            synchronized(this) {
                runCatching {
                    val mgr = AppWidgetManager.getInstance(ctx)
                    val store = Store(ctx)
                    val id = store.current(store.load())
                    ids.forEach { mgr.updateAppWidget(it, views(ctx, id, mgr.getAppWidgetOptions(it))) }
                }.onFailure { Log.e("Rasayel", "widget update failed", it) }
            }
        }

        /** The widget showing verse [id] (null: no verses are on), for a widget of the size in [options]. */
        fun views(ctx: Context, id: String?, options: Bundle): RemoteViews {
            val v = RemoteViews(ctx.packageName, R.layout.verse_widget)
            val open = Intent(ctx, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                if (id != null) putExtra(Notifier.EXTRA_VERSE, id)
            }
            v.setOnClickPendingIntent(android.R.id.background, PendingIntent.getActivity(
                ctx, 30, open, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ))
            if (id == null) {
                v.setTextViewText(R.id.widget_label, ctx.getString(R.string.app_name))
                v.setImageViewBitmap(R.id.widget_verse, null)
                return v
            }
            val q = Quran.get(ctx)
            val ref = VerseRef.parse(id)
            val text = q.text(ref)
            v.setTextViewText(R.id.widget_label, "${ctx.getString(R.string.app_name)} · ${q.label(ref)}")
            // Upright phone: the narrowest width and the tallest height Android reports. 0 = not known yet.
            val w = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH).takeIf { it > 0 } ?: 250
            val h = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT).takeIf { it > 0 } ?: 110
            val m = ctx.resources.displayMetrics
            // minus the padding and the label line in res/layout/verse_widget.xml
            val pw = ((w - 32) * m.density).toInt().coerceIn(1, m.widthPixels)
            val ph = ((h - 28) * m.density - 20 * m.scaledDensity).toInt().coerceIn(1, m.heightPixels / 2)
            v.setImageViewBitmap(R.id.widget_verse, verseBitmap(ctx, text, pw, ph))
            v.setContentDescription(R.id.widget_verse, text)
            return v
        }

        /** [text] centred in w×h px, as large as fits; a long verse in a small widget ends with "…". */
        @Suppress("DEPRECATION") // scaledDensity: fine for one size, and the only way before API 34
        fun verseBitmap(ctx: Context, text: String, w: Int, h: Int): Bitmap {
            val sp = ctx.resources.displayMetrics.scaledDensity
            val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                typeface = runCatching { ctx.resources.getFont(R.font.amiri_quran) }.getOrDefault(Typeface.SERIF)
            }
            fun layout(size: Float, lines: Int = Int.MAX_VALUE): StaticLayout {
                paint.textSize = size * sp
                return StaticLayout.Builder.obtain(text, 0, text.length, paint, w)
                    .setAlignment(Layout.Alignment.ALIGN_CENTER)
                    .setTextDirection(TextDirectionHeuristics.RTL)
                    .setMaxLines(lines)
                    .setEllipsize(TextUtils.TruncateAt.END)
                    .build()
            }
            var size = MAX_SP
            var l = layout(size)
            while (l.height > h && size > MIN_SP) {
                size -= 1f
                l = layout(size)
            }
            if (l.height > h) {
                val fit = (0 until l.lineCount).count { l.getLineBottom(it) <= h }
                l = layout(size, maxOf(1, fit))
            }
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            Canvas(bmp).apply {
                translate(0f, maxOf(0f, (h - l.height) / 2f))
                l.draw(this)
            }
            return bmp
        }
    }
}
