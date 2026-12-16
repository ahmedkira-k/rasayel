package io.github.ahmedkirak.rasayel

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.ahmedkirak.rasayel.core.Merge
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/** state.json: defaults, saving, recovery, locking, the shuffle bag and the user's verse list. */
@RunWith(AndroidJUnit4::class)
class StoreTest {
    @get:Rule val reset = ResetRule()
    private val store get() = Env.store()
    private val cat get() = store.catalog

    @Test fun tcS01_firstRunDefaults() {
        File(Env.ctx.filesDir, "state.json").delete() // Env.reset writes the older test baseline
        val st = store.load()
        assertTrue(st.active)
        assertEquals("popup", st.display)
        assertEquals("system", st.theme)
        assertEquals("interval", st.settings.mode)
        assertEquals(5, st.settings.intervalMinutes)
        assertFalse(st.settings.quietEnabled)
        assertFalse(st.popupFallback) // locked phone: nothing, the verse waits
        assertFalse(st.onboarded)     // the permissions screen comes first
        assertEquals(cat.version, st.user.seenCatalogVersion) // first run: nothing counts as "new"
        assertTrue(Merge.new(cat, st.user).isEmpty())
        assertEquals(cat.verses.size, store.active(st).size)
        assertTrue(File(Env.ctx.filesDir, "state.json").exists())
    }

    @Test fun tcS02_everyFieldSurvivesSaveAndLoad() {
        val t = Env.now().withNano(0)
        store.update { st ->
            st.settings = st.settings.copy(mode = "fixed", intervalMinutes = 10, quietEnabled = false, quietStart = "22:00",
                quietEnd = "06:30", fixedTimes = listOf("08:00", "20:15"), randomStart = "10:00", randomEnd = "18:00",
                randomCount = 5, randomMinGap = 30)
            st.display = "popup"; st.theme = "dark"; st.popupFallback = false; st.popupSeconds = 15; st.active = false
            st.lastFire = t; st.lastVerse = "94:5"; st.bag.addAll(listOf("2:152", "2:153"))
            st.user.custom.add("1:2"); st.user.disabledDefaults.add("13:28")
            st.log.add("line"); st.pendingPopup = "2:186"; st.pendingUntil = t.plusMinutes(20)
        }
        val st = store.load()
        val s = st.settings
        assertEquals("fixed", s.mode); assertEquals(10, s.intervalMinutes); assertFalse(s.quietEnabled)
        assertEquals("22:00", s.quietStart); assertEquals("06:30", s.quietEnd); assertEquals(listOf("08:00", "20:15"), s.fixedTimes)
        assertEquals("10:00", s.randomStart); assertEquals("18:00", s.randomEnd); assertEquals(5, s.randomCount); assertEquals(30, s.randomMinGap)
        assertEquals("popup", st.display); assertEquals("dark", st.theme); assertFalse(st.popupFallback)
        assertEquals(15, st.popupSeconds); assertFalse(st.active)
        assertEquals(t, st.lastFire); assertEquals("94:5", st.lastVerse); assertEquals(listOf("2:152", "2:153"), st.bag)
        assertEquals(listOf("1:2"), st.user.custom); assertEquals(listOf("13:28"), st.user.disabledDefaults)
        assertEquals(listOf("line"), st.log); assertEquals("2:186", st.pendingPopup); assertEquals(t.plusMinutes(20), st.pendingUntil)
    }

    @Test fun tcS03_corruptFileIsKeptAsideAndAppStartsFresh() {
        File(Env.ctx.filesDir, "state.json").writeText("{ this is not json")
        val st = store.load()
        assertTrue(st.active)
        assertTrue(File(Env.ctx.filesDir, "state.json.bad").exists())
        assertEquals("{ this is not json", File(Env.ctx.filesDir, "state.json.bad").readText())
    }

    @Test fun tcS04_emptyAndPartialFilesFallBackToDefaults() {
        File(Env.ctx.filesDir, "state.json").writeText("{}")
        val st = store.load()
        assertTrue(st.active); assertEquals(120, st.settings.intervalMinutes); assertNull(st.pendingPopup)
        // a file from an older version keeps the old meaning of missing keys, and skips the permissions screen
        assertEquals("notification", st.display); assertTrue(st.popupFallback); assertTrue(st.onboarded)
    }

    @Test fun tcS19_onboardedSurvivesSaveAndLoad() {
        store.update { it.onboarded = false }
        assertFalse(store.load().onboarded)
        store.update { it.onboarded = true }
        assertTrue(store.load().onboarded)
    }

    @Test fun tcS05_popupSecondsOutOfRangeIsClamped() {
        File(Env.ctx.filesDir, "state.json").writeText("""{"settings":{"popup_seconds":500}}""")
        assertEquals(20, store.load().popupSeconds)
        File(Env.ctx.filesDir, "state.json").writeText("""{"settings":{"popup_seconds":0}}""")
        assertEquals(2, store.load().popupSeconds)
    }

    @Test fun tcS06_screenSaveKeepsWhatTheAlarmWroteMeanwhile() {
        val ui = store.load() // the screen's copy
        val fired = Env.now().withNano(0)
        store.update { it.lastFire = fired; it.lastVerse = "93:3"; it.log.add(0, "from alarm"); it.pendingPopup = "93:5"; it.pendingUntil = fired }
        ui.theme = "light" // a change on the screen
        store.saveFromUi(ui)
        val disk = store.load()
        assertEquals("light", disk.theme)
        assertEquals(fired, disk.lastFire); assertEquals("93:3", disk.lastVerse); assertEquals("from alarm", disk.log.first())
        assertEquals("93:5", disk.pendingPopup)
        assertEquals(fired, ui.lastFire) // and the screen sees it too
    }

    @Test fun tcS07_parallelUpdatesLoseNothing() {
        val pool = Executors.newFixedThreadPool(8)
        val done = CountDownLatch(40)
        repeat(40) { i -> pool.execute { store.update { it.log.add("w$i") }; done.countDown() } }
        assertTrue(done.await(30, TimeUnit.SECONDS))
        pool.shutdown()
        assertEquals(40, store.load().log.count { it.startsWith("w") })
    }

    @Test fun tcS08_shuffleBagShowsEveryVerseOnceBeforeRepeating() {
        val st = store.load()
        val n = store.active(st).size
        val seen = (1..n).map { store.pickNext(st)!! }
        assertEquals(n, seen.toSet().size)
    }

    @Test fun tcS09_noSameVerseTwiceInARowAcrossBags() {
        val st = store.load()
        val n = store.active(st).size
        var prev: String? = null
        repeat(n * 6) {
            val v = store.pickNext(st)!!
            assertNotEquals("same verse twice in a row", prev, v)
            prev = v
        }
    }

    @Test fun tcS10_nothingToPickWhenEveryVerseIsOff() {
        val st = store.load()
        store.active(st).forEach { Merge.remove(cat, st.user, it) }
        assertTrue(store.active(st).isEmpty())
        assertNull(store.pickNext(st))
    }

    @Test fun tcS11_removedVerseLeavesTheBag() {
        val st = store.load()
        store.pickNext(st)
        val gone = st.bag.first()
        Merge.remove(cat, st.user, gone)
        repeat(store.active(st).size) { assertNotEquals(gone, store.pickNext(st)) }
    }

    @Test fun tcS12_invalidCustomIdIsIgnoredNotFatal() {
        val st = store.load()
        st.user.custom.addAll(listOf("115:1", "2:999", "nonsense"))
        assertEquals(cat.verses.size, store.active(st).size)
        assertTrue(store.pickNext(st) != null)
    }

    @Test fun tcS13_removeThenUndoRestoresADefault() {
        val st = store.load()
        val id = cat.verses.first().id
        Merge.remove(cat, st.user, id)
        assertFalse(id in store.active(st))
        Merge.add(cat, st.user, id)
        assertTrue(id in store.active(st))
        assertTrue(st.user.disabledDefaults.isEmpty() && st.user.custom.isEmpty())
    }

    @Test fun tcS14_addingTheSameVerseTwiceKeepsOneCopy() {
        val st = store.load()
        Merge.add(cat, st.user, "1:2"); Merge.add(cat, st.user, "1:2")
        Merge.add(cat, st.user, cat.verses.first().id) // already a default
        assertEquals(listOf("1:2"), st.user.custom)
        assertEquals(1, store.active(st).count { it == "1:2" })
    }

    @Test fun tcS15_restoreDefaultsKeepsTheUsersOwn() {
        val st = store.load()
        Merge.add(cat, st.user, "1:2")
        cat.verses.take(3).forEach { Merge.remove(cat, st.user, it.id) }
        Merge.restoreDefaults(st.user)
        assertEquals(cat.verses.size + 1, store.active(st).size)
        assertTrue("1:2" in store.active(st))
    }

    @Test fun tcS16_removingAUsersVerseDeletesIt() {
        val st = store.load()
        Merge.add(cat, st.user, "1:2")
        Merge.remove(cat, st.user, "1:2")
        assertTrue(st.user.custom.isEmpty() && st.user.disabledDefaults.isEmpty())
    }

    @Test fun tcS17_oldWordIdsAreMovedPastTheBasmala() {
        // saved before the basmala was dropped from ayah 1: word numbers counted it as 4 words
        File(Env.ctx.filesDir, "state.json").writeText("""{"user":{"seen_catalog_version":1,"disabled_defaults":[],
            "custom":["112:1#5-8","112:1#1-4","1:1#1-4","2:255"]},"bag":["112:1#5-8","112:1#2-3"],"last_verse":"112:1#5-8",
            "pending_popup":"112:1#2-3","pending_until":"2026-12-15T10:00"}""")
        val st = store.load()
        assertEquals(listOf("112:1#1-4", "1:1#1-4", "2:255"), st.user.custom)
        assertEquals(listOf("112:1#1-4"), st.bag)
        assertEquals("112:1#1-4", st.lastVerse)
        assertNull(st.pendingPopup); assertNull(st.pendingUntil)
        store.save(st)
        assertEquals(listOf("112:1#1-4", "1:1#1-4", "2:255"), store.load().user.custom) // not shifted twice
        assertTrue(File(Env.ctx.filesDir, "state.json").readText().contains("\"text_version\": 2"))
    }

    @Test fun tcS18_firstRunCountsTheCatalogAsAnnounced() {
        assertEquals(cat.version, store.load().announcedCatalogVersion)
        File(Env.ctx.filesDir, "state.json").writeText("{}") // from an older version of the app
        assertEquals(0, store.load().announcedCatalogVersion)
    }
}
