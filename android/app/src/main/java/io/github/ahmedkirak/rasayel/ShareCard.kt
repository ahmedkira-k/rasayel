package io.github.ahmedkirak.rasayel

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * The verse as a story-size picture (1080 x 1920) in one of eleven calm designs, drawn in code
 * (no image files, so the app stays small). Coordinates below are in a 360 x 640 design grid.
 */
object ShareCard {
    const val W = 1080
    const val H = 1920

    enum class Style(val key: String, val title: String) {
        PAPER("paper", "ورق"), NIGHT("night", "ليل"), SKY("sky", "سما ورمل"), GREEN("green", "أخضر هادي"),
        PARCHMENT("parchment", "ورق قديم"), DAWN("dawn", "فجر"), DUNES("dunes", "كثبان"), MOON("moon", "ليلة قمر"),
        OLIVE("olive", "غصن زيتون"), WATERCOLOUR("watercolour", "ألوان مية"), SEA("sea", "بحر هادي"),
    }

    /** Colours of a design, the band the verse sits in (top..bottom in design units), and an optional soft glow behind the text. */
    private class Look(
        val bg: Int, val verse: Int, val label: Int, val brand: Int, val dot: Int,
        val top: Float = 40f, val bottom: Float = 560f, val glow: Int = 0, val glowR: Float = 0f, val orn: Boolean = false,
    )

    private fun look(s: Style) = when (s) {
        Style.PAPER -> Look(0xFFF6F3EC.toInt(), 0xFF0B4D3C.toInt(), 0xFFB8892E.toInt(), 0xFF6E6A61.toInt(), 0xFF0F6B53.toInt())
        Style.NIGHT -> Look(0xFF0D1A16.toInt(), 0xFFF6E3B5.toInt(), 0xFF74D6B1.toInt(), 0xFFB4BDB8.toInt(), 0xFFE3BD62.toInt())
        Style.SKY -> Look(0xFFE7EEF0.toInt(), 0xFF2E4A52.toInt(), 0xFF7A8E93.toInt(), 0xFF8A7E6A.toInt(), 0xFF2E4A52.toInt())
        Style.GREEN -> Look(0xFFDCE6DA.toInt(), 0xFF24432F.toInt(), 0xFF5D7A62.toInt(), 0xFF3F5C46.toInt(), 0xFF24432F.toInt())
        Style.PARCHMENT -> Look(0xFFF1E6CF.toInt(), 0xFF123F31.toInt(), 0xFF9A7333.toInt(), 0xFF7D6A4A.toInt(), 0xFF0F6B53.toInt(), orn = true)
        Style.DAWN -> Look(0xFFE9E2DA.toInt(), 0xFF2C3E36.toInt(), 0xFF8A6A3A.toInt(), 0xFFEEF1E8.toInt(), 0xFFE7C27A.toInt(),
            bottom = 440f, glow = 0xB3FFF6E8.toInt(), glowR = 5f)
        Style.DUNES -> Look(0xFFF1E2CB.toInt(), 0xFF4A3222.toInt(), 0xFF8C6237.toInt(), 0xFFFBEBD2.toInt(), 0xFFFBEBD2.toInt(),
            bottom = 440f, glow = 0x99FFF4E2.toInt(), glowR = 5f)
        Style.MOON -> Look(0xFF0C2630.toInt(), 0xFFF4E8C8.toInt(), 0xFFD9B866.toInt(), 0xFFAFC2BB.toInt(), 0xFFD9B866.toInt(),
            top = 150f, bottom = 540f, glow = 0x73000000, glowR = 7f)
        Style.OLIVE -> Look(0xFFF4F1E8.toInt(), 0xFF24412F.toInt(), 0xFF8C7A45.toInt(), 0xFF5F6F57.toInt(), 0xFF4F5E35.toInt(),
            top = 70f, bottom = 520f)
        Style.WATERCOLOUR -> Look(0xFFFBF8F1.toInt(), 0xFF1D4637.toInt(), 0xFF9C7B3D.toInt(), 0xFF5E7A6C.toInt(), 0xFF1D4637.toInt())
        Style.SEA -> Look(0xFFF1EADD.toInt(), 0xFF2A4549.toInt(), 0xFF7E6A49.toInt(), 0xFFE9F0EE.toInt(), 0xFFF3DDB0.toInt(),
            bottom = 380f, glow = 0x99FFF8EE.toInt(), glowR = 5f)
    }

    /** The background colour of a design (tests use it to check that something was drawn on top). */
    fun background(s: Style): Int = look(s).bg

    private const val PREFS = "share"
    private const val KEY = "style"

    fun saved(ctx: Context): Style {
        val k = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return Style.entries.firstOrNull { it.key == k } ?: Style.PAPER
    }

    fun save(ctx: Context, s: Style) {
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, s.key).apply()
    }

    /** Draws the card. [w] x [h] keeps the 9:16 shape; small sizes are used for the previews. */
    fun render(ctx: Context, style: Style, text: String, label: String, w: Int = W, h: Int = H): Bitmap {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val u = w / 360f // one design unit
        val lk = look(style)
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)
        c.drawColor(lk.bg)
        decorate(c, style, u, fill)

        val quran = ctx.resources.getFont(R.font.amiri_quran)
        val serif = Typeface.create(Typeface.SERIF, Typeface.NORMAL)
        val pad = 44 * u
        val width = (w - 2 * pad).toInt()

        val lp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = serif; color = lk.label; textSize = 22 * u; halo(lk, u) }
        val lab = layout("﴿ $label ﴾", lp, width)
        val orn = if (style == Style.PAPER || lk.orn) layout("۞", TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = quran; color = lk.label; textSize = 30 * u
        }, width) else null
        val gap = 14 * u

        // The free space: below the top margin, above the app name at the bottom.
        val top = lk.top * u
        val bottom = lk.bottom * u
        val room = bottom - top - (orn?.height?.plus(gap) ?: 0f) - gap - lab.height

        // Verse: start at the design size and shrink until it fits (the longest ayah, 2:282, needs ~10).
        val vp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = quran; color = lk.verse; halo(lk, u) }
        var size = 38 * u
        var verse: StaticLayout
        while (true) {
            vp.textSize = size
            verse = layout(text, vp, width)
            if (verse.height <= room || size <= 6 * u) break
            size *= 0.94f
        }

        val total = (orn?.height?.plus(gap) ?: 0f) + verse.height + gap + lab.height
        var y = top + (bottom - top - total) / 2f
        for (l in listOfNotNull(orn, verse, lab)) {
            c.save(); c.translate(pad, y); l.draw(c); c.restore()
            y += l.height + gap
        }

        // App name with a small dot, at the bottom.
        val bp = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = serif; color = lk.brand; textSize = 22 * u }
        val name = "رسايل"
        val tw = bp.measureText(name)
        val r = 5 * u
        val x0 = (w - (tw + 10 * u + 2 * r)) / 2f
        val base = h - 34 * u
        c.drawText(name, x0, base, bp)
        fill.color = lk.dot
        c.drawCircle(x0 + tw + 10 * u + r, base - 7 * u, r, fill)
        return bmp
    }

    /** A soft light (or shadow) behind the text, so it reads well over a picture. */
    private fun TextPaint.halo(lk: Look, u: Float) {
        if (lk.glow != 0) setShadowLayer(lk.glowR * u, 0f, 0f, lk.glow)
    }

    private fun layout(t: String, p: TextPaint, width: Int): StaticLayout =
        StaticLayout.Builder.obtain(t, 0, t.length, p, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setTextDirection(TextDirectionHeuristics.RTL)
            .setIncludePad(true)
            .build()

    private fun decorate(c: Canvas, s: Style, u: Float, p: Paint) {
        fun circle(x: Float, y: Float, r: Float, col: Long) { p.color = col.toInt(); c.drawCircle(x * u, y * u, r * u, p) }
        when (s) {
            Style.PAPER -> {
                p.style = Paint.Style.STROKE; p.strokeWidth = 2 * u; p.color = 0xFFD9C48F.toInt()
                c.drawRoundRect(RectF(18 * u, 18 * u, 342 * u, 622 * u), 14 * u, 14 * u, p)
                p.style = Paint.Style.FILL
            }
            Style.NIGHT -> {
                circle(276f, 74f, 22f, 0xFFE3BD62) // crescent: a gold moon...
                circle(288f, 66f, 22f, 0xFF0D1A16) // ...with the night over part of it
                circle(63f, 83f, 3f, 0xFFE3BD62)
                circle(122f, 142f, 2f, 0xFFC8F2E0)
                circle(182f, 58f, 2f, 0xFFC8F2E0)
                circle(288f, 522f, 2f, 0xFFC8F2E0)
            }
            Style.SKY -> {
                p.color = 0xFFEFE6D6.toInt(); c.drawRect(0f, 422 * u, 360 * u, 640 * u, p)
                p.color = 0xFFF4EEE3.toInt(); c.drawOval(RectF(-72 * u, 354 * u, 432 * u, 474 * u), p)
            }
            Style.GREEN -> {
                circle(50f, 50f, 110f, 0xFFCBDAC8)
                circle(280f, 580f, 140f, 0xFFC3D4BF)
            }
            Style.PARCHMENT -> ShareArt(c, u).parchment()
            Style.DAWN -> ShareArt(c, u).dawn()
            Style.DUNES -> ShareArt(c, u).dunes()
            Style.MOON -> ShareArt(c, u).moon()
            Style.OLIVE -> ShareArt(c, u).olive()
            Style.WATERCOLOUR -> ShareArt(c, u).watercolour()
            Style.SEA -> ShareArt(c, u).sea()
        }
    }

    /** Writes the full-size card to the app's cache and returns it. */
    fun write(ctx: Context, style: Style, text: String, label: String): File {
        val dir = File(ctx.cacheDir, "share").apply { mkdirs() }
        val f = File(dir, "rasayel-verse.png")
        val bmp = render(ctx, style, text, label)
        f.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
        return f
    }

    fun authority(ctx: Context) = "${ctx.packageName}.share"

    fun imageIntent(ctx: Context, f: File): Intent {
        val uri = FileProvider.getUriForFile(ctx, authority(ctx), f)
        return Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri) // lets the share sheet show a preview
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    fun textIntent(text: String, label: String) = Intent(Intent.ACTION_SEND).apply {
        type = "text/plain"
        putExtra(Intent.EXTRA_TEXT, "${SystemFont.verse(text)}\n﴿$label﴾")
    }
}

/** Pick a design, then share the verse as a picture (or as plain text). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(text: String, label: String, onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    var style by remember { mutableStateOf(ShareCard.saved(ctx)) }
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    // Drawing eleven designs (each fitting the verse) is too slow for the main thread:
    // draw them in the background, the chosen one first, and show each as it's ready.
    val previews = remember(text, label) { mutableStateMapOf<ShareCard.Style, ImageBitmap>() }
    LaunchedEffect(text, label) {
        val order = listOf(style) + ShareCard.Style.entries.filter { it != style }
        for (s in order) {
            if (s in previews) continue
            previews[s] = withContext(Dispatchers.Default) { ShareCard.render(ctx, s, text, label, 270, 480).asImageBitmap() }
        }
    }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(bottom = 16.dp)) {
            Text("شارك الآية كصورة", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 20.dp))
            Spacer(Modifier.height(14.dp))
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                ShareCard.Style.entries.forEach { s ->
                    val on = s == style
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(if (on) 3.dp else 1.dp, if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                            color = Color.Transparent,
                            modifier = Modifier.testTag("share_${s.key}")
                                .semantics { selected = on; contentDescription = s.title }
                                .clickable { style = s },
                        ) {
                            val img = previews[s]
                            if (img != null) Image(img, null, Modifier.size(width = 108.dp, height = 192.dp))
                            else Box(Modifier.size(width = 108.dp, height = 192.dp).background(MaterialTheme.colorScheme.surfaceVariant))
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(s.title, style = MaterialTheme.typography.labelMedium,
                            color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(18.dp))
            Button(
                enabled = !busy,
                onClick = {
                    busy = true
                    ShareCard.save(ctx, style)
                    val chosen = style
                    scope.launch { // the full-size picture takes a moment to draw and compress
                        try {
                            val f = withContext(Dispatchers.IO) { ShareCard.write(ctx, chosen, text, label) }
                            ctx.startActivity(Intent.createChooser(ShareCard.imageIntent(ctx, f), "شارك الآية"))
                            onDismiss()
                        } finally {
                            busy = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp).height(50.dp),
            ) { Text("شارك كصورة") }
            TextButton(
                onClick = {
                    ctx.startActivity(Intent.createChooser(ShareCard.textIntent(text, label), "شارك الآية"))
                    onDismiss()
                },
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
            ) { Text("شارك كنص") }
        }
    }
}
