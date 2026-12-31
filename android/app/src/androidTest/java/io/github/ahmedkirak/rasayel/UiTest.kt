package io.github.ahmedkirak.rasayel

import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** The real screens, driven like a user: home, settings, adding and removing verses. */
@RunWith(AndroidJUnit4::class)
class UiTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(ResetRule()).around(compose)

    private fun count(n: Int) = when {
        n == 1 -> "آية واحدة"; n == 2 -> "آيتين"; n in 3..10 -> "$n آيات"; else -> "$n آية"
    }
    private val defaults get() = Env.store().catalog.verses.size
    private fun text(s: String): SemanticsNodeInteraction = compose.onNodeWithText(s)
    private fun settled(cond: () -> Boolean) = compose.waitUntil(5_000) { cond() }

    /** The FAB merges its label away from the merged tree: find the label itself. */
    private fun addButton() = compose.onNodeWithText("أضف آية", useUnmergedTree = true)

    private fun openSettings() {
        compose.onNodeWithContentDescription("الإعدادات").performClick()
        text("الإعدادات").assertExists()
    }

    // ---------------------------------------------------------------- home

    @Test fun tcU01_homeShowsTitleSwitchAndVerses() {
        text("رسايل").assertExists()
        text("لعلّها رسالة ليك").assertExists()
        text("الرسايل شغّالة").assertExists()
        text("آياتي").assertExists()
        text(count(defaults)).assertExists()
        addButton().assertExists()
    }

    @Test fun tcU02_switchOffStopsMessagesAndTheAlarm() {
        text("الرسايل شغّالة").performClick()
        // "موقوفة" shows on the switch row and on the hero card: the row comes first
        compose.onAllNodesWithText("الرسايل موقوفة").onFirst().assertExists()
        settled { !Env.state().active }
        assertTrue(Env.waitUntil(3000) { !Env.hasAlarm() })
        compose.onAllNodesWithText("الرسايل موقوفة").onFirst().performClick()
        text("الرسايل شغّالة").assertExists()
        settled { Env.state().active }
        assertTrue(Env.waitUntil(3000) { Env.hasAlarm() })
    }

    @Test fun tcU06_homeAsksForTheCardPermissionOnlyWhileItIsMissing() {
        val row = "عشان الكارت يظهر على الشاشة"
        text("الرسايل شغّالة").assertExists()
        text(row).assertDoesNotExist() // notification mode: the card needs nothing
        text("عشان الرسايل توصل في معادها").assertDoesNotExist() // tests run with exact alarms allowed
        Env.overlay(false)
        Env.store().update { it.display = "popup" }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(5_000) { compose.onAllNodesWithText(row).fetchSemanticsNodes().isNotEmpty() }
        text("اسمح").assertExists()
        // allowed in system settings, then back to the app: the row goes away by itself
        Env.overlay(true)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(androidx.lifecycle.Lifecycle.State.RESUMED)
        compose.waitUntil(5_000) { compose.onAllNodesWithText(row).fetchSemanticsNodes().isEmpty() }
        Env.overlay(false)
    }

    @Test fun tcU03_removeVerseThenUndo() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("شيل"))
        compose.onAllNodes(hasContentDescription("شيل")).onFirst().performClick()
        text(count(defaults - 1)).assertExists()
        settled { Env.state().user.disabledDefaults.size == 1 }
        text("تراجع").performClick()
        text(count(defaults)).assertExists()
        settled { Env.state().user.disabledDefaults.isEmpty() }
    }

    @Test fun tcU07_markAVerseAsLovedAndBack() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("دي لمستني"))
        val first = Env.store().catalog.verses.first().id
        val heart = compose.onAllNodes(hasContentDescription("دي لمستني")).onFirst()
        heart.assertIsOff().performClick()
        settled { Env.state().loved == listOf(first) }
        heart.assertIsOn()
        val label = Quran.get(Env.ctx).label(io.github.ahmedkirak.rasayel.core.VerseRef.parse(first))
        compose.onAllNodesWithText(label).onFirst().performClick()
        text("دي لمستني: بتظهرلك أكتر من غيرها").assertExists()
        compose.onNodeWithContentDescription("دي لمستني").performClick()
        settled { Env.state().loved.isEmpty() }
        text("دي لمستني: بتظهرلك أكتر من غيرها").assertDoesNotExist()
    }

    @Test fun tcU08_homeShowsTheSnoozeAndEndsIt() {
        text("شغّلها دلوقتي").assertDoesNotExist()
        Alarms.snooze(Env.ctx, Env.store())
        compose.waitUntil(10_000) { compose.onAllNodesWithText("شغّلها دلوقتي").fetchSemanticsNodes().isNotEmpty() }
        text("شغّلها دلوقتي").performClick()
        text("شغّلها دلوقتي").assertDoesNotExist()
        settled { Env.state().snoozeUntil == null }
    }

    @Test fun tcU04_openAVerse() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("شيل"))
        val first = Env.store().catalog.verses.first().id
        val label = Quran.get(Env.ctx).label(io.github.ahmedkirak.rasayel.core.VerseRef.parse(first))
        compose.onAllNodesWithText(label).onFirst().performClick()
        compose.onNodeWithContentDescription("شارك").assertExists()
        compose.onNodeWithContentDescription("رجوع").performClick()
        text("آياتي").assertExists()
    }

    @Test fun tcU05_shareOpensTheDesignPicker() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("شيل"))
        val first = Env.store().catalog.verses.first().id
        val label = Quran.get(Env.ctx).label(io.github.ahmedkirak.rasayel.core.VerseRef.parse(first))
        compose.onAllNodesWithText(label).onFirst().performClick()
        compose.onNodeWithContentDescription("شارك").performClick()
        text("شارك الآية كصورة").assertExists()
        for (s in ShareCard.Style.entries) compose.onNodeWithTag("share_${s.key}").assertExists()
        compose.onNodeWithTag("share_paper").assertIsSelected()
        compose.onNodeWithTag("share_night").performClick().assertIsSelected()
        compose.onNodeWithTag("share_paper").assertIsNotSelected()
        text("شارك كصورة").assertExists()
        text("شارك كنص").assertExists()
    }

    // ---------------------------------------------------------------- add

    @Test fun tcU10_addAWholeAyahFromASurah() {
        addButton().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("الفاتحة")
        compose.onNode(hasText("الفاتحة") and !hasSetTextAction()).performClick()
        text("اختار الآية اللي عايزها").assertExists()
        compose.onNode(hasText("آية 2")).performClick()
        text("اختار اللي يوصلك").assertExists()
        text("أضف للآيات").performClick()
        text(count(defaults + 1)).assertExists()
        settled { Env.state().user.custom == listOf("1:2") }
    }

    @Test fun tcU11_addPartOfAnAyah() {
        addButton().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("الفاتحة")
        compose.onNode(hasText("الفاتحة") and !hasSetTextAction()).performClick()
        compose.onNode(hasText("آية 2")).performClick()
        val w = Quran.get(Env.ctx).words(1, 2)
        compose.onAllNodesWithText(w[1]).onFirst().performClick()
        compose.onAllNodesWithText(w[2]).onFirst().performClick()
        text("ارجع للآية كاملة").assertExists()
        text("أضف للآيات").performClick()
        settled { Env.state().user.custom == listOf("1:2#2-3") }
    }

    @Test fun tcU12_addARunOfAyat() {
        addButton().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("الفاتحة")
        compose.onNode(hasText("الفاتحة") and !hasSetTextAction()).performClick()
        compose.onNode(hasText("آية 2")).performClick()
        compose.onNodeWithContentDescription("زوّد").performClick()
        text("كمّل لحد آية 3").assertExists()
        text("أضف للآيات").performClick()
        settled { Env.state().user.custom == listOf("1:2-3") }
    }

    @Test fun tcU13_searchByWordsFindsTheAyah() {
        addButton().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("فإني قريب")
        text("آيات فيها «فإني قريب»").assertExists()
        compose.onNode(hasText("البقرة · 186")).performClick()
        text("اختار اللي يوصلك").assertExists()
    }

    @Test fun tcU14_searchWithNoResults() {
        addButton().performClick()
        compose.onNode(hasSetTextAction()).performTextInput("zzzz")
        text("مفيش نتايج. جرّب كلمة تانية من الآية.").assertExists()
    }

    @Test fun tcU15_backFromAddReturnsHome() {
        addButton().performClick()
        compose.onNodeWithContentDescription("رجوع").performClick()
        text("آياتي").assertExists()
    }

    // ---------------------------------------------------------------- settings

    @Test fun tcU20_chooseTenMinutes() {
        openSettings()
        text("10 دقايق").performClick()
        settled { Env.state().settings.intervalMinutes == 10 }
    }

    @Test fun tcU21_everyIntervalChipSaves() {
        openSettings()
        listOf(5 to "5 دقايق", 15 to "ربع ساعة", 30 to "نص ساعة", 60 to "ساعة", 120 to "ساعتين", 180 to "3 ساعات",
            240 to "4 ساعات", 360 to "6 ساعات", 720 to "12 ساعة").forEach { (m, label) ->
            text(label).performScrollTo().performClick()
            settled { Env.state().settings.intervalMinutes == m }
        }
    }

    @Test fun tcU22_debugBuildHasTheOneMinuteTestChip() {
        openSettings()
        assertEquals(BuildConfig.DEBUG, compose.onAllNodesWithText("تجربة", substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun tcU23_switchModes() {
        openSettings()
        text("مواعيد").performClick()
        text("كل يوم في المواعيد دي").assertExists()
        settled { Env.state().settings.mode == "fixed" }
        text("عشوائي").performClick()
        text("كام مرة في اليوم").assertExists()
        settled { Env.state().settings.mode == "random" }
        text("كل فترة").performClick()
        text("كل قد إيه؟").assertExists()
        settled { Env.state().settings.mode == "interval" }
    }

    @Test fun tcU24_quietHoursSwitch() {
        openSettings()
        val before = Env.state().settings.quietEnabled
        compose.onNode(androidx.compose.ui.test.isToggleable() and androidx.compose.ui.test.hasAnySibling(hasText("ساعات هدوء")))
            .performClick()
        settled { Env.state().settings.quietEnabled != before }
    }

    @Test fun tcU25_popupOptionShowsItsSettings() {
        openSettings()
        text("كارت").performScrollTo().performClick()
        settled { Env.state().display == "popup" }
        text("لو الموبايل مقفول").performScrollTo().assertExists()
        text("5 ث").performScrollTo().performClick()
        settled { Env.state().popupSeconds == 5 }
        text("إشعار").performScrollTo().performClick()
        settled { Env.state().display == "notification" }
    }

    @Test fun tcU26_themeChoice() {
        openSettings()
        text("غامق").performScrollTo().performClick()
        settled { Env.state().theme == "dark" }
        text("فاتح").performScrollTo().performClick()
        settled { Env.state().theme == "light" }
        text("تلقائي").performScrollTo().performClick()
        settled { Env.state().theme == "system" }
    }

    @Test fun tcU27_tryAMessageNow() {
        openSettings()
        text("جرّب رسالة دلوقتي").performScrollTo().performClick()
        assertTrue(Env.waitUntil { Env.verseNotification() != null })
        assertTrue(Env.state().log.first().msg.startsWith("تجربة: "))
    }

    @Test fun tcU28_restoreDefaults() {
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("شيل"))
        compose.onAllNodes(hasContentDescription("شيل")).onFirst().performClick()
        settled { Env.state().user.disabledDefaults.size == 1 }
        openSettings()
        text("رجّع الآيات الافتراضية").performScrollTo().performClick()
        settled { Env.state().user.disabledDefaults.isEmpty() }
        compose.onNodeWithContentDescription("رجوع").performClick()
        text(count(defaults)).assertExists()
    }

    @Test fun tcU29_debugToolsOnlyInDebug() {
        openSettings()
        val export = compose.onAllNodesWithText("تصدير الآيات (verses.json)").fetchSemanticsNodes().isNotEmpty()
        assertEquals(BuildConfig.DEBUG, export)
    }

    @Test fun tcU30_settingsChangeRebooksTheAlarm() {
        openSettings()
        text("10 دقايق").performClick()
        settled { Env.state().settings.intervalMinutes == 10 }
        assertTrue(Env.waitUntil(3000) { Env.hasAlarm() })
        compose.onNodeWithContentDescription("رجوع").performClick()
        text("آياتي").assertExists()
    }

    @Test fun tcU31_screenSurvivesRotation() {
        compose.activityRule.scenario.onActivity { it.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_LANDSCAPE }
        compose.waitForIdle()
        text("رسايل").assertExists()
        compose.activityRule.scenario.onActivity { it.requestedOrientation = android.content.pm.ActivityInfo.SCREEN_ORIENTATION_PORTRAIT }
        compose.waitForIdle()
        text("الرسايل شغّالة").assertExists()
        assertFalse(Env.state().log.any { it.msg.startsWith("خطأ") })
    }

    @Test fun tcU32_rotationKeepsTheOpenScreen() {
        openSettings()
        compose.activityRule.scenario.recreate()
        text("الإعدادات").assertExists()
        text("الرسايل توصل إمتى؟").assertExists()
    }
}
