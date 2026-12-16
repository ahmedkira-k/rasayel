package io.github.ahmedkirak.rasayel

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith
import java.io.File

/** A new install opens on the permissions screen; it can be opened again from Settings. */
@RunWith(AndroidJUnit4::class)
class OnboardingTest {
    private val compose = createEmptyComposeRule()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(ResetRule()).around(compose)

    private fun newInstall() = File(Env.ctx.filesDir, "state.json").delete() // Env.reset wrote the test baseline
    private fun shown(text: String) = compose.waitUntil(5_000) { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    @Test fun tcO01_newInstallOpensOnPermissionsThenHome() {
        newInstall()
        ActivityScenario.launch(MainActivity::class.java).use { sc ->
            shown("أهلاً بيك في «رسايل»")
            compose.onNodeWithText("النوتفكيشن").assertExists()
            compose.onNodeWithText("الظهور فوق التطبيقات").assertExists()
            // the test device has notifications and the overlay allowed: both show as given
            assertTrue(compose.onAllNodesWithText("مسموح").fetchSemanticsNodes().size >= 2)
            assertFalse(Env.state().onboarded)
            assertTrue(Env.waitUntil(5000) { Env.hasAlarm() }) // the first alarm is booked before the screen is left
            compose.onNodeWithText("يلا نبدأ").performScrollTo().performClick()
            shown("آياتي")
            assertTrue(Env.waitUntil(3000) { Env.state().onboarded })
            sc.recreate()
            shown("آياتي")
            compose.onNodeWithText("أهلاً بيك في «رسايل»").assertDoesNotExist()
        }
    }

    @Test fun tcO02_missingPermissionShowsAllowButton() {
        newInstall()
        Env.overlay(false)
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("أهلاً بيك في «رسايل»")
            assertTrue(compose.onAllNodesWithText("اسمح").fetchSemanticsNodes().isNotEmpty())
        }
    }

    @Test fun tcO03_existingUserSkipsItAndOpensItFromSettings() {
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("آياتي")
            compose.onNodeWithText("أهلاً بيك في «رسايل»").assertDoesNotExist()
            compose.onNodeWithContentDescription("الإعدادات").performClick()
            compose.onNodeWithText("الصلاحيات").performScrollTo().performClick()
            shown("دوس «اسمح» جنب أي إذن ناقص، ووافق، وارجع هنا.")
            compose.onNodeWithText("تمام").performScrollTo().performClick()
            shown("آياتي")
        }
    }

    @Test fun tcO04_missingOverlayOpensThePermissionsScreenThenHomeKeepsAsking() {
        Env.store().update { it.display = "popup"; it.active = false } // an older install, sending paused
        Env.overlay(false)
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("محتاجين منك إذن")
            assertTrue(compose.onAllNodesWithText("اسمح").fetchSemanticsNodes().isNotEmpty())
            compose.onNodeWithText("تمام").performScrollTo().performClick()
            shown("الآيات مش هتظهر Pop-up") // skipped: Home still asks
        }
        Env.overlay(true)
        ActivityScenario.launch(MainActivity::class.java).use {
            shown("آياتي")
            compose.onNodeWithText("محتاجين منك إذن").assertDoesNotExist()
            compose.onNodeWithText("الآيات مش هتظهر Pop-up").assertDoesNotExist()
        }
    }
}
