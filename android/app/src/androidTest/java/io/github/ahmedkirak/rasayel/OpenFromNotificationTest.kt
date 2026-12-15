package io.github.ahmedkirak.rasayel

import android.app.Activity
import android.content.Intent
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/** Tapping a verse notification opens that verse in the reader. */
@RunWith(AndroidJUnit4::class)
class OpenFromNotificationTest {
    private val compose = createEmptyComposeRule()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(ResetRule()).around(compose)

    private fun open(id: String) = ActivityScenario.launch<MainActivity>(
        Intent(Env.ctx, MainActivity::class.java).putExtra(Notifier.EXTRA_VERSE, id),
    )

    @Test fun tcN01_partialVerseOpensHighlighted() {
        open("2:186#5-6").use {
            compose.onNodeWithText("الجزء الملوّن هو اللي اخترته، ومعروض في سياق الآية كاملة.").assertExists()
            compose.onNodeWithContentDescription("شارك").assertExists()
            compose.onNodeWithContentDescription("رجوع").performClick()
            compose.onNodeWithText("آياتي").assertExists()
        }
    }

    @Test fun tcN02_wholeVerseOpens() {
        val id = "1:2"
        open(id).use {
            compose.onNodeWithText(Quran.get(Env.ctx).ayah(1, 2)).assertExists()
        }
    }

    @Test fun tcN03_theRealNotificationTapOpensTheVerse() {
        Notifier.showVerse(Env.ctx, "2:186#5-6")
        val n = Env.awaitVerseNotification()!!.notification
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            var first: Activity? = null
            sc.onActivity { first = it }
            n.contentIntent.send()
            compose.waitUntil(5_000) {
                compose.onAllNodesWithText("الجزء الملوّن هو اللي اخترته، ومعروض في سياق الآية كاملة.").fetchSemanticsNodes().isNotEmpty()
            }
            // The tap starts the app with NEW_TASK, so it can open a second screen in a task of
            // its own instead of reusing the first one. Close that one too: left open, it keeps
            // the first screen paused behind it, where the scenario may fail to close it.
            closeAllBut(first)
        }
    }

    private fun closeAllBut(keep: Activity?) {
        fun others(): List<Activity> {
            val reg = ActivityLifecycleMonitorRegistry.getInstance()
            return Stage.values().filter { it != Stage.DESTROYED }
                .flatMap { reg.getActivitiesInStage(it) }.filter { it is MainActivity && it !== keep }
        }
        Env.inst.runOnMainSync { others().forEach { it.finish() } }
        Env.waitUntil(10_000) {
            var none = false
            Env.inst.runOnMainSync { none = others().isEmpty() }
            none
        }
    }

    @Test fun tcN04_rotationDoesNotReopenTheVerse() {
        open("1:2").use { sc ->
            compose.onNodeWithText(Quran.get(Env.ctx).ayah(1, 2)).assertExists()
            compose.onNodeWithContentDescription("رجوع").performClick()
            compose.onNodeWithText("آياتي").assertExists()
            sc.recreate() // what rotation or a dark-mode switch does
            compose.onNodeWithText("آياتي").assertExists()
            assertTrue(compose.onAllNodesWithContentDescription("شارك").fetchSemanticsNodes().isEmpty()) // not on the verse
        }
    }

    @Test fun tcN05_badVerseIdOpensHomeInsteadOfCrashing() {
        for (bad in listOf("999:1", "2:1#1-99", "nonsense", "")) {
            open(bad).use { compose.onNodeWithText("آياتي").assertExists() }
        }
    }
}
