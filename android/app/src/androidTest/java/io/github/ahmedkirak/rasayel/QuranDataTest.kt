package io.github.ahmedkirak.rasayel

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ahmedkirak.rasayel.core.Arabic
import io.github.ahmedkirak.rasayel.core.QuranText
import io.github.ahmedkirak.rasayel.core.VerseRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The Quran text, surah list and verse catalog as shipped inside the APK. */
@RunWith(AndroidJUnit4::class)
class QuranDataTest {
    private val q = Quran.get(Env.ctx)
    private val cat = loadCatalog(Env.ctx)

    @Test fun tcQ01_has114SurahsAnd6236Ayat() {
        assertEquals(114, q.surahs.size)
        assertEquals(6236, q.surahs.sumOf { it.ayat })
        q.surahs.forEachIndexed { i, s -> assertEquals(i + 1, s.n) }
    }

    @Test fun tcQ02_everyAyahHasText() {
        q.surahs.forEach { s -> (1..s.ayat).forEach { a -> assertTrue("empty ${s.n}:$a", q.ayah(s.n, a).isNotBlank()) } }
    }

    @Test fun tcQ03_knownAyahText() {
        // straight from the shipped file, not retyped (diacritics are easy to get subtly wrong)
        val line = Env.ctx.assets.open("quran-simple.txt").bufferedReader().useLines { l -> l.first { it.startsWith("1|2|") } }
        assertEquals(line.substringAfter("1|2|").trim(), q.ayah(1, 2))
        assertEquals("الفاتحة", q.surahs[0].name)
    }

    @Test fun tcQ04_catalogLoadsAndEveryIdIsValid() {
        assertTrue(cat.verses.isNotEmpty())
        assertTrue(cat.version >= 1)
        cat.verses.forEach { v ->
            assertTrue("invalid catalog id ${v.id}", q.isValid(v.id))
            assertTrue("added_in out of range for ${v.id}", v.addedIn in 1..cat.version)
        }
        assertEquals("duplicate ids", cat.verses.size, cat.verses.map { it.id }.toSet().size)
    }

    @Test fun tcQ05_everyCatalogVerseRendersTextAndLabel() {
        cat.verses.forEach { v ->
            val ref = VerseRef.parse(v.id)
            assertTrue("no text for ${v.id}", q.text(ref).isNotBlank())
            assertTrue("bad label for ${v.id}", q.label(ref).startsWith(q.surahs[ref.surah - 1].name))
        }
    }

    @Test fun tcQ06_partialVerseIsTheChosenWords() {
        assertEquals(q.words(2, 186).subList(4, 6).joinToString(" "), q.text(VerseRef.parse("2:186#5-6")))
        assertEquals(q.words(1, 2).subList(1, 3).joinToString(" "), q.text(VerseRef.parse("1:2#2-3")))
        assertEquals(2, q.text(VerseRef.parse("2:186#5-6")).split(" ").size)
    }

    @Test fun tcQ06b_rubMarkHiddenButStillCounted() {
        // The loaded text keeps ۞ (so word numbers in ids don't move); shown text drops it.
        assertEquals(QuranText.RUB_MARK, q.words(15, 49).first())
        assertFalse(q.text(VerseRef.parse("15:49")).contains(QuranText.RUB_MARK))
        assertFalse(q.text(VerseRef.parse("39:52-53")).contains(QuranText.RUB_MARK))
        assertEquals(q.text(VerseRef.parse("15:49#2-3")), q.text(VerseRef.parse("15:49#1-3")))
        assertTrue(q.isValid(VerseRef.parse("15:49#1-7")))
    }

    @Test fun tcQ07_runOfAyatIsNumbered() {
        val t = q.text(VerseRef.parse("94:5-6"))
        assertTrue(t.contains("﴿5﴾") && t.contains("﴿6﴾"))
        assertEquals("الشرح · 5–6", q.label(VerseRef.parse("94:5-6")))
    }

    @Test fun tcQ08_invalidIdsAreRefused() {
        listOf("115:1", "1:8", "0:1", "2:0", "2:5-3", "1:2#1-99", "abc", "", "2:286#0-3").forEach {
            assertFalse("should be invalid: '$it'", q.isValid(it))
        }
    }

    @Test fun tcQ09_searchIgnoresDiacritics() {
        val hits = q.search("فإني قريب")
        assertTrue("2:186 not found in $hits", 2 to 186 in hits)
    }

    @Test fun tcQ10_searchNeedsTwoLettersAndCapsResults() {
        assertTrue(q.search("ا").isEmpty())
        assertTrue(q.search("").isEmpty())
        assertTrue(q.search("الله").size <= 50)
        assertTrue(q.search("zzzz").isEmpty())
    }

    @Test fun tcQ11_wordsSplitOnSpaces() {
        assertEquals(4, q.words(1, 2).size)
    }

    @Test fun tcQ12_basmalaIsNotPartOfAyah1() {
        // the shipped file keeps it in front of ayah 1; the app drops it on load
        val raw = Env.ctx.assets.open("quran-simple.txt").bufferedReader().useLines { l ->
            l.filter { it.contains("|1|") && !it.startsWith("#") }.associate { it.substringBefore("|").toInt() to it.split("|", limit = 3)[2].trim() }
        }
        assertEquals(raw[1], q.ayah(1, 1)) // al-Fatiha: the basmala IS ayah 1
        assertEquals(raw[9], q.ayah(9, 1)) // at-Tawba has none
        assertEquals("قل هو الله احد", Arabic.normalize(q.ayah(112, 1)))
        assertEquals("الم", Arabic.normalize(q.ayah(2, 1)))
        (1..114).filter { it != 1 && it != 9 }.forEach { s ->
            assertEquals("surah $s", "بسم", Arabic.normalize(raw.getValue(s).split(" ")[0]))
            assertFalse("surah $s still has it", Arabic.normalize(q.ayah(s, 1)).startsWith("بسم الله الرحمن الرحيم"))
            assertEquals("surah $s", raw.getValue(s).split(" ").size - 4, q.words(s, 1).size)
        }
        assertTrue(q.isValid("112:1#1-4")); assertFalse(q.isValid("112:1#1-5"))
    }
}
