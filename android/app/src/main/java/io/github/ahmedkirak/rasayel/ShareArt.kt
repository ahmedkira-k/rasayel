package io.github.ahmedkirak.rasayel

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import java.util.Random
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * The natural-looking backgrounds of the share card: paper, dawn, dunes, moon, olive, watercolour
 * and sea. All drawn in code (gradients, a small noise tile, paths, blur), so the app stays small.
 * Coordinates are in the 360 x 640 design grid; [u] is one design unit in pixels.
 * Random parts use fixed seeds, so the same card always looks the same.
 */
internal class ShareArt(private val c: Canvas, private val u: Float) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)

    private fun pen(): Paint {
        p.reset(); p.isAntiAlias = true; p.isFilterBitmap = true
        return p
    }

    private fun col(color: Long, a: Float = 1f): Int {
        val c0 = color.toInt()
        return Color.argb((a * 255).roundToInt().coerceIn(0, 255), Color.red(c0), Color.green(c0), Color.blue(c0))
    }

    private fun blur(r: Float) = BlurMaskFilter(max(r * u, 0.5f), BlurMaskFilter.Blur.NORMAL)

    private fun fill(color: Long) = c.drawColor(color.toInt())

    private fun whole() = c.drawRect(0f, 0f, 360 * u, 640 * u, p)

    /** A top-to-bottom gradient through [colors] at heights [ys], painted from [y0] to [y1]. */
    private fun vgrad(ys: FloatArray, colors: LongArray, y0: Float = 0f, y1: Float = 640f) {
        val first = ys.first(); val span = ys.last() - first
        val stops = FloatArray(ys.size) { (ys[it] - first) / span }
        pen().shader = LinearGradient(0f, first * u, 0f, ys.last() * u, IntArray(colors.size) { colors[it].toInt() }, stops, Shader.TileMode.CLAMP)
        c.drawRect(0f, y0 * u, 360 * u, y1 * u, p)
    }

    /** A soft round light, strongest at the middle and gone at [r]. */
    private fun glow(x: Float, y: Float, r: Float, color: Long, a: Float) {
        pen().shader = RadialGradient(x * u, y * u, r * u, intArrayOf(col(color, a), col(color, a * 0.4f), col(color, 0f)),
            floatArrayOf(0f, 0.45f, 1f), Shader.TileMode.CLAMP)
        c.drawCircle(x * u, y * u, r * u, p)
    }

    /** Fine grain over the whole card, like paper or film. */
    private fun grain(seed: Long, strength: Float) {
        pen().shader = BitmapShader(noise(seed), Shader.TileMode.REPEAT, Shader.TileMode.REPEAT).apply {
            setLocalMatrix(Matrix().apply { setScale(u / 3f, u / 3f) })
        }
        p.alpha = (strength * 255).roundToInt()
        whole()
    }

    /** The top line of a hill or dune: a sum of gentle waves around [y0]. */
    private fun ridge(y0: Float, amp: Float, waves: Array<FloatArray>, phase: Float): Path {
        val path = Path()
        for (i in 0..90) {
            val x = i * 4f
            var y = y0
            for (w in waves) y += amp * w[0] * sin(2 * PI.toFloat() * w[1] * x / 360f + w[2] + phase)
            if (i == 0) path.moveTo(x * u, y * u) else path.lineTo(x * u, y * u)
        }
        return path
    }

    private fun below(top: Path) = Path(top).apply { lineTo(360 * u, 640 * u); lineTo(0f, 640 * u); close() }

    fun parchment() {
        fill(0xFFF1E6CF)
        glow(180f, 300f, 330f, 0xFFFBF5E8, 0.9f)
        pen().shader = RadialGradient(180 * u, 320 * u, 420 * u, intArrayOf(col(0xFFC9AE7C, 0f), col(0xFFC9AE7C, 0.12f), col(0xFFC9AE7C, 0.75f)),
            floatArrayOf(0f, 0.45f, 0.87f), Shader.TileMode.CLAMP)
        whole() // older, darker edges
        glow(70f, 120f, 60f, 0xFFB89660, 0.10f)
        glow(300f, 520f, 80f, 0xFFB89660, 0.08f)
        glow(280f, 90f, 40f, 0xFFB89660, 0.07f)
        val rnd = Random(7)
        pen().style = Paint.Style.STROKE
        p.strokeWidth = 0.33f * u
        repeat(500) { // paper fibres
            val x = rnd.nextFloat() * 360; val y = rnd.nextFloat() * 640
            val dx = (rnd.nextFloat() * 2 - 1) * 30; val dy = (rnd.nextFloat() * 2 - 1) * 2
            p.color = col(0xFFA88B5A, 0.04f + rnd.nextFloat() * 0.07f)
            c.drawLine(x * u, y * u, (x + dx) * u, (y + dy) * u, p)
        }
        grain(3, 0.14f)
        pen().style = Paint.Style.STROKE
        p.color = 0xFFB8955A.toInt()
        p.strokeWidth = 1.2f * u
        c.drawRoundRect(RectF(20 * u, 20 * u, 340 * u, 620 * u), 8 * u, 8 * u, p)
        p.strokeWidth = 0.6f * u
        c.drawRoundRect(RectF(25 * u, 25 * u, 335 * u, 615 * u), 8 * u, 8 * u, p)
    }

    fun dawn() {
        vgrad(floatArrayOf(0f, 190f, 360f, 470f, 640f), longArrayOf(0xFFC9D9E3, 0xFFE9E2DA, 0xFFF6DDC2, 0xFFF3CFA6, 0xFFE8B98C))
        glow(180f, 455f, 230f, 0xFFFFF3DC, 0.95f)
        pen().color = 0xFFFFF8EC.toInt()
        p.maskFilter = blur(6f)
        c.drawCircle(180 * u, 455 * u, 18 * u, p) // the sun, just rising
        p.color = col(0xFFFFFFFF, 0.45f)
        p.maskFilter = blur(10f)
        for (o in arrayOf(floatArrayOf(20f, 300f, 150f, 14f), floatArrayOf(190f, 330f, 160f, 12f), floatArrayOf(90f, 380f, 130f, 10f)))
            c.drawOval(o[0] * u, o[1] * u, (o[0] + o[2]) * u, (o[1] + o[3]) * u, p) // thin haze
        val waves = arrayOf(floatArrayOf(1f, 1.2f, 0f), floatArrayOf(0.45f, 2.7f, 1f), floatArrayOf(0.2f, 5.3f, 2f))
        val hills = arrayOf(floatArrayOf(468f, 10f, 0f), floatArrayOf(500f, 14f, 1.3f), floatArrayOf(538f, 12f, 2.4f), floatArrayOf(585f, 9f, 3.6f))
        val tones = longArrayOf(0xFFC3C9B1, 0xFF9DAD97, 0xFF667F6C, 0xFF48604F) // far hills fade into the morning haze
        hills.forEachIndexed { i, h ->
            pen().color = tones[i].toInt()
            c.drawPath(below(ridge(h[0], h[1], waves, h[2])), p)
        }
        grain(11, 0.05f)
    }

    fun dunes() {
        vgrad(floatArrayOf(0f, 260f, 420f), longArrayOf(0xFFE7D7C3, 0xFFF1E2CB, 0xFFEFCFA5))
        glow(250f, 420f, 200f, 0xFFFFF4E0, 0.8f)
        val waves = arrayOf(floatArrayOf(1f, 0.8f, 0f), floatArrayOf(0.35f, 1.9f, 0.7f))
        val dunes = arrayOf(floatArrayOf(452f, 16f, 0.2f), floatArrayOf(500f, 20f, 1.9f), floatArrayOf(560f, 18f, 3.1f))
        val tones = arrayOf(longArrayOf(0xFFE2BC8B, 0xFFD7AA75), longArrayOf(0xFFD6A46D, 0xFFC18A55), longArrayOf(0xFFC48E58, 0xFFA87443))
        dunes.forEachIndexed { i, d ->
            val top = ridge(d[0], d[1], waves, d[2])
            val body = below(top)
            pen().shader = LinearGradient(0f, (d[0] - 25) * u, 0f, (d[0] + 60) * u, tones[i][0].toInt(), tones[i][1].toInt(), Shader.TileMode.CLAMP)
            c.drawPath(body, p)
            pen().shader = LinearGradient(0f, 0f, 360 * u, 0f, col(0xFF6B4A2A, 0.07f), col(0xFFFFFFFF, 0.04f), Shader.TileMode.CLAMP)
            c.drawPath(body, p) // light from the right
            c.save()
            c.clipPath(body)
            pen().style = Paint.Style.STROKE
            p.strokeWidth = 2 * u
            p.color = col(0xFFFBE6C6, 0.6f)
            p.maskFilter = blur(2f)
            c.drawPath(top, p) // sunlit crest
            c.restore()
        }
        pen().style = Paint.Style.STROKE
        p.strokeWidth = 0.7f * u
        p.color = col(0xFF9A6A3D, 0.35f)
        for (r in arrayOf(floatArrayOf(60f, 600f), floatArrayOf(120f, 585f), floatArrayOf(220f, 607f), floatArrayOf(300f, 592f), floatArrayOf(170f, 622f), floatArrayOf(330f, 618f)))
            c.drawArc((r[0] - 60) * u, r[1] * u, (r[0] + 60) * u, (r[1] + 14) * u, 200f, 140f, false, p) // wind ripples
        grain(21, 0.08f)
    }

    fun moon() {
        vgrad(floatArrayOf(0f, 320f, 640f), longArrayOf(0xFF071722, 0xFF0C2630, 0xFF123A33))
        glow(260f, 120f, 260f, 0xFF2A5A55, 0.45f)
        glow(268f, 110f, 70f, 0xFFF4EBD0, 0.35f)
        val rnd = Random(5)
        pen()
        repeat(260) {
            val x = rnd.nextFloat() * 360; val y = rnd.nextFloat() * 512; val k = rnd.nextFloat()
            val r = when { k < 0.5f -> 0.25f; k < 0.8f -> 0.35f; k < 0.95f -> 0.5f; else -> 0.75f }
            val near = min(1f, hypot(x - 268f, y - 110f) / 90f) // fewer stars by the moon
            p.color = col(0xFFFFF6E0, (0.35f + rnd.nextFloat() * 0.65f) * near)
            c.drawCircle(x * u, y * u, max(r * u, 0.6f), p)
        }
        pen().shader = RadialGradient(274 * u, 116 * u, 30 * u, 0xFFE6DBC0.toInt(), 0xFFF3EAD2.toInt(), Shader.TileMode.CLAMP)
        c.drawCircle(268 * u, 110 * u, 22 * u, p)
        for (m in arrayOf(floatArrayOf(262f, 104f, 5f), floatArrayOf(276f, 118f, 4f), floatArrayOf(266f, 121f, 3f)))
            glow(m[0], m[1], m[2], 0xFFCFC2A2, 0.6f)
        pen().shader = LinearGradient(0f, 520 * u, 0f, 640 * u, col(0xFF3E6A60, 0f), col(0xFF3E6A60, 0.35f), Shader.TileMode.CLAMP)
        c.drawRect(0f, 520 * u, 360 * u, 640 * u, p) // low mist
        grain(31, 0.05f)
    }

    fun olive() {
        fill(0xFFF4F1E8)
        pen().shader = RadialGradient(180 * u, 320 * u, 400 * u, intArrayOf(col(0xFFE6E3D3, 0f), col(0xFFE6E3D3, 0.6f)),
            floatArrayOf(0.3f, 1f), Shader.TileMode.CLAMP)
        whole()
        grain(41, 0.09f)
        branch(-6f, 640f, -1.05f, 250f, 13, 1f, 3, floatArrayOf(0.38f, 1f, 0.52f, -1f, 0.66f, 1f))
        branch(366f, 4f, 2.2f, 160f, 9, 0.75f, 4, floatArrayOf())
    }

    /** An olive twig from ([x0], [y0]) at angle [ang]; [olives] holds pairs of (place along it, side). */
    private fun branch(x0: Float, y0: Float, ang: Float, len: Float, leaves: Int, s: Float, seed: Long, olives: FloatArray) {
        val pts = Array(41) { i ->
            val t = i / 40f
            floatArrayOf(x0 + cos(ang) * len * t + sin(t * 3) * 6 * s, y0 + sin(ang) * len * t - sin(t * 2.4f) * 10 * s)
        }
        val stem = Path()
        pts.forEachIndexed { i, q -> if (i == 0) stem.moveTo(q[0] * u, q[1] * u) else stem.lineTo(q[0] * u, q[1] * u) }
        val green = LinearGradient(0f, 0f, 0f, 640 * u, 0xFF8FA889.toInt(), 0xFF6F8E6C.toInt(), Shader.TileMode.CLAMP)
        pen().style = Paint.Style.STROKE
        p.strokeWidth = 1.6f * u * s
        p.strokeCap = Paint.Cap.ROUND
        p.shader = green
        p.alpha = 220
        c.drawPath(stem, p)
        val rnd = Random(seed)
        pen().shader = green
        for (k in 0 until leaves) {
            val t = 0.08f + 0.9f * k / leaves
            val q = pts[(t * 40).toInt()]
            val side = if (k % 2 == 1) 1 else -1
            val la = ang + side * (0.55f + rnd.nextFloat() * 0.4f)
            val ln = (26 + rnd.nextFloat() * 8) * s * (1 - 0.35f * t)
            val wd = (6.5f + rnd.nextFloat() * 1.5f) * s * (1 - 0.3f * t)
            p.alpha = 190 + (rnd.nextFloat() * 50).toInt()
            c.drawPath(leaf(q[0], q[1], la, ln, wd), p)
        }
        pen()
        for (i in 0 until olives.size / 2) {
            val q = pts[(olives[2 * i] * 40).toInt()]
            val ox = q[0] + olives[2 * i + 1] * 6 * s; val oy = q[1] + 7 * s
            p.color = 0xFF55663A.toInt()
            c.drawOval((ox - 4.2f * s) * u, (oy - 5.6f * s) * u, (ox + 4.2f * s) * u, (oy + 5.6f * s) * u, p)
            p.color = col(0xFF8A9A5E, 0.5f)
            c.drawCircle((ox - 1.2f * s) * u, (oy - 1.8f * s) * u, 1.4f * s * u, p)
        }
    }

    private fun leaf(x: Float, y: Float, ang: Float, ln: Float, wd: Float): Path {
        val ca = cos(ang); val sa = sin(ang)
        val half = List(24) { j -> val t = j / 23f; floatArrayOf(t * ln, sin(PI.toFloat() * t) * wd / 2 * (1 - 0.2f * t)) }
        val outline = half + half.reversed().map { floatArrayOf(it[0], -it[1]) }
        val path = Path()
        outline.forEachIndexed { j, q ->
            val px = (x + q[0] * ca - q[1] * sa) * u; val py = (y + q[0] * sa + q[1] * ca) * u
            if (j == 0) path.moveTo(px, py) else path.lineTo(px, py)
        }
        path.close()
        return path
    }

    fun watercolour() {
        fill(0xFFFBF8F1)
        val colors = longArrayOf(0xFF7FAE8E, 0xFFE0B65E, 0xFF7FB3AE, 0xFFA9C98F, 0xFFE8C27A, 0xFF9CC3A6)
        val blobs = arrayOf( // x, y, r, strength
            floatArrayOf(30f, 60f, 150f, 0.6f), floatArrayOf(310f, 40f, 115f, 0.5f), floatArrayOf(340f, 570f, 165f, 0.55f),
            floatArrayOf(20f, 610f, 140f, 0.55f), floatArrayOf(200f, 650f, 105f, 0.45f), floatArrayOf(370f, 300f, 75f, 0.4f),
        )
        blobs.forEachIndexed { i, b ->
            val rnd = Random(51L + i)
            val ovals = List(7) {
                val dx = (rnd.nextFloat() * 2 - 1) * b[2] * 0.3f; val dy = (rnd.nextFloat() * 2 - 1) * b[2] * 0.3f
                val rr = b[2] * (0.55f + rnd.nextFloat() * 0.35f)
                RectF((b[0] + dx - rr) * u, (b[1] + dy - rr * 0.8f) * u, (b[0] + dx + rr) * u, (b[1] + dy + rr * 0.8f) * u)
            }
            c.saveLayerAlpha(null, (b[3] * 0.75f * 255).roundToInt())
            pen().color = col(colors[i], 0.55f)
            p.maskFilter = blur(14f)
            ovals.forEach { c.drawOval(it, p) } // overlapping washes pool like real pigment
            p.style = Paint.Style.STROKE
            p.strokeWidth = 3 * u
            p.color = col(colors[i], 0.25f)
            p.maskFilter = blur(3f)
            ovals.forEach { c.drawOval(it, p) } // a darker edge where the paint dried
            c.restore()
        }
        grain(51, 0.12f)
    }

    fun sea() {
        vgrad(floatArrayOf(0f, 330f, 395f), longArrayOf(0xFFDCE6E8, 0xFFF1EADD, 0xFFF5E6CF), 0f, 395f)
        glow(180f, 395f, 150f, 0xFFFFF6E6, 0.8f)
        vgrad(floatArrayOf(395f, 470f, 640f), longArrayOf(0xFF9DB7B5, 0xFF6F9594, 0xFF3E6A6D), 395f, 640f)
        val rnd = Random(61)
        pen().strokeCap = Paint.Cap.ROUND
        p.maskFilter = blur(0.5f)
        repeat(170) { // the sun's path on the water
            val y = 397 + rnd.nextFloat() * 243
            val spread = 12 + (y - 395) * 0.55f
            val x = 180 + rnd.nextGaussian().toFloat() * spread * 0.45f
            val ln = (4 + rnd.nextFloat() * 12) * (1 + (y - 395) / 120)
            p.strokeWidth = (0.33f + rnd.nextFloat() * 0.6f) * u
            p.color = col(0xFFFFF3DA, (0.31f + rnd.nextFloat() * 0.55f) * 0.8f)
            c.drawLine((x - ln) * u, y * u, (x + ln) * u, y * u, p)
        }
        pen().color = col(0xFFE8EEE9, 0.7f)
        p.strokeWidth = 1 * u
        c.drawLine(0f, 395.5f * u, 360 * u, 395.5f * u, p) // horizon
        grain(62, 0.05f)
    }

    companion object {
        private val tiles = HashMap<Long, Bitmap>()

        /** A 128 px tile of random light and dark specks, the same for the same [seed]. */
        @Synchronized
        fun noise(seed: Long): Bitmap = tiles.getOrPut(seed) {
            val n = 128
            val rnd = Random(seed)
            val px = IntArray(n * n) {
                val v = rnd.nextFloat()
                val a = (abs(v - 0.5f) * 2 * 255).toInt()
                if (v < 0.5f) Color.argb(a, 0, 0, 0) else Color.argb(a, 255, 255, 255)
            }
            Bitmap.createBitmap(px, n, n, Bitmap.Config.ARGB_8888)
        }
    }
}
