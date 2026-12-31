package io.github.ahmedkirak.rasayel

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

class SystemFontTest {
    private val data = File(System.getProperty("dataDir") ?: "../../data")
    private val ayat = File(data, "quran-simple.txt").readLines()
        .filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split("|", limit = 3)[2] }

    @Test fun everyAyahIsUnchangedWithoutTheJoiner() {
        assertEquals(6236, ayat.size)
        ayat.forEach {
            assertFalse("the Tanzil text itself must not have a joiner", SystemFont.ZWJ in it)
            assertEquals(it, SystemFont.verse(it).replace(SystemFont.ZWJ.toString(), ""))
        }
    }

    @Test fun theNameOfAllahGetsAJoinerEverywhere() {
        // lam, shadda, fatha, heh: the second half of the word, whatever comes before it
        val broken = Regex("\u0644[\u064B-\u0652\u0670]*\u0644\u0651\u064E\u0647")
        assertTrue("expected the word in the text", ayat.count { broken.containsMatchIn(it) } > 1900)
        ayat.forEach { assertFalse(it, broken.containsMatchIn(SystemFont.verse(it))) }
    }

    @Test fun joinerSitsBetweenTheMarksAndTheHeh() {
        val basmala = SystemFont.verse(ayat.first()).split(" ")[1]
        assertEquals("\u0627\u0644\u0644\u0651\u064E\u200D\u0647\u0650", basmala)
    }

    @Test fun wordsStayTheSameAndASecondPassAddsNothing() {
        ayat.forEach {
            val v = SystemFont.verse(it)
            assertEquals(it.split(" ").size, v.split(" ").size)
            assertEquals(v, SystemFont.verse(v))
        }
    }
}
