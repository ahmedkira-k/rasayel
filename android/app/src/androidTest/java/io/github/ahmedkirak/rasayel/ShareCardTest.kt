package io.github.ahmedkirak.rasayel

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ahmedkirak.rasayel.core.VerseRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** The verse picture: every design draws, long verses fit, and the file reaches the share sheet. */
@RunWith(AndroidJUnit4::class)
class ShareCardTest {
    @get:Rule val reset = ResetRule()
    private val ctx = Env.ctx
    private val q = Quran.get(ctx)
    private val short = "أَلَا بِذِكۡرِ ٱللَّهِ تَطۡمَئِنُّ ٱلۡقُلُوبُ"
    private val u = ShareCard.W / 360f

    /** Rows where [a] and [b] differ: what the verse text itself put on the card. */
    private fun textRows(a: Bitmap, b: Bitmap): List<Int> {
        val w = a.width
        val ra = IntArray(w); val rb = IntArray(w)
        return (0 until a.height).filter { y ->
            a.getPixels(ra, 0, w, 0, y, w, 1); b.getPixels(rb, 0, w, 0, y, w, 1)
            !ra.contentEquals(rb)
        }
    }

    private fun card(s: ShareCard.Style, text: String, label: String = "الرعد · 28") = ShareCard.render(ctx, s, text, label)

    @Test fun tcH01_everyDesignIsStorySizeAndDrawsTheVerse() {
        for (s in ShareCard.Style.entries) {
            val with = card(s, short)
            assertEquals(ShareCard.W, with.width)
            assertEquals(ShareCard.H, with.height)
            val rows = textRows(with, card(s, ""))
            assertTrue("$s: no verse drawn", rows.size > 60)
        }
    }

    @Test fun tcH02_longestAyahFitsAboveTheAppName() {
        val longest = q.ayah(2, 282)
        assertTrue(longest.length > 500)
        for (s in ShareCard.Style.entries) {
            val rows = textRows(card(s, longest, "البقرة · 282"), card(s, "", "البقرة · 282"))
            assertTrue("$s: nothing drawn", rows.isNotEmpty())
            assertTrue("$s: text cut at the top (${rows.first()})", rows.first() > 20 * u)
            assertTrue("$s: text runs into the name (${rows.last()})", rows.last() < ShareCard.H - 70 * u)
        }
    }

    @Test fun tcH03_everyCatalogVerseFits() {
        for (v in Env.store().catalog.verses) {
            val ref = VerseRef.parse(v.id)
            val rows = textRows(card(ShareCard.Style.PAPER, q.text(ref), q.label(ref)), card(ShareCard.Style.PAPER, "", q.label(ref)))
            assertTrue("${v.id}: nothing drawn", rows.isNotEmpty())
            assertTrue("${v.id}: runs into the name", rows.last() < ShareCard.H - 70 * u)
        }
    }

    /** The sea design leaves the least room (the verse stays above the horizon), so every catalog verse must fit there too. */
    @Test fun tcH09_everyCatalogVerseStaysAboveTheSea() {
        for (v in Env.store().catalog.verses) {
            val ref = VerseRef.parse(v.id)
            val rows = textRows(card(ShareCard.Style.SEA, q.text(ref), q.label(ref)), card(ShareCard.Style.SEA, "", q.label(ref)))
            assertTrue("${v.id}: nothing drawn", rows.isNotEmpty())
            assertTrue("${v.id}: text cut at the top", rows.first() > 20 * u)
            assertTrue("${v.id}: runs into the sea (${rows.last()})", rows.last() < 395 * u)
        }
    }

    @Test fun tcH10_sameCardEveryTime() {
        for (s in ShareCard.Style.entries) {
            val a = card(s, short); val b = card(s, short)
            assertTrue("$s: two draws differ", textRows(a, b).isEmpty())
        }
    }

    @Test fun tcH04_writesAFullSizePng() {
        val f = ShareCard.write(ctx, ShareCard.Style.NIGHT, short, "الرعد · 28")
        assertTrue(f.length() > 10_000)
        val b = BitmapFactory.decodeFile(f.path)
        assertEquals(ShareCard.W, b.width)
        assertEquals(ShareCard.H, b.height)
    }

    @Test fun tcH05_shareIntentHandsOverAReadableImage() {
        val f = ShareCard.write(ctx, ShareCard.Style.SKY, short, "الرعد · 28")
        val i = ShareCard.imageIntent(ctx, f)
        assertEquals(Intent.ACTION_SEND, i.action)
        assertEquals("image/png", i.type)
        assertTrue(i.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        @Suppress("DEPRECATION") val uri = i.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
        assertNotNull(uri)
        assertEquals("content", uri!!.scheme)
        assertEquals(ShareCard.authority(ctx), uri.authority)
        val b = ctx.contentResolver.openInputStream(uri)!!.use { BitmapFactory.decodeStream(it) }
        assertEquals(ShareCard.W, b.width)
    }

    @Test fun tcH06_textShareKeepsVerseAndReference() {
        val i = ShareCard.textIntent(short, "الرعد · 28")
        assertEquals("text/plain", i.type)
        assertEquals("${SystemFont.verse(short)}\n﴿الرعد · 28﴾", i.getStringExtra(Intent.EXTRA_TEXT))
    }

    @Test fun tcH07_chosenDesignIsRemembered() {
        assertEquals(ShareCard.Style.PAPER, ShareCard.saved(ctx))
        ShareCard.save(ctx, ShareCard.Style.GREEN)
        assertEquals(ShareCard.Style.GREEN, ShareCard.saved(ctx))
    }

    @Test fun tcH08_partAndRunOfAyatDraw() {
        for (id in listOf("2:186#5-6", "94:5-6")) {
            val ref = VerseRef.parse(id)
            val rows = textRows(card(ShareCard.Style.GREEN, q.text(ref), q.label(ref)), card(ShareCard.Style.GREEN, "", q.label(ref)))
            assertTrue("$id: nothing drawn", rows.size > 30)
        }
    }
}
