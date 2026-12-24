package io.github.ahmedkirak.rasayel

import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import io.github.ahmedkirak.rasayel.core.VerseRef
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.runner.RunWith

/**
 * Google Play phone screenshots, taken on the real screens. The number in each file name
 * is its place on the store page (Play shows at most 8). Skipped in normal test runs:
 * .github/workflows/store-screenshots.yml runs it with the instrumentation argument storeShots=1
 * and pulls the PNGs from /data/local/tmp/shots (the shell user writes there, and the files
 * outlive the app being uninstalled at the end of the run).
 */
@RunWith(AndroidJUnit4::class)
class StoreShotsTest {
    private val compose = createAndroidComposeRule<MainActivity>()
    @get:Rule val chain: RuleChain = RuleChain.outerRule(ResetRule()).around(compose)

    private val dir = "/data/local/tmp/shots"

    private fun demo(vararg extras: String) =
        Env.sh("am broadcast -a com.android.systemui.demo ${extras.joinToString(" ")}")

    /** A clean status bar: fixed clock, full battery and Wi-Fi, no stray icons. */
    private fun demoMode() {
        Env.sh("settings put global sysui_demo_allowed 1")
        demo("-e command enter")
        demo("-e command clock -e hhmm 0930")
        demo("-e command battery -e level 100 -e plugged false")
        demo("-e command network -e wifi show -e level 4 -e fully true")
        demo("-e command network -e mobile hide")
        demo("-e command notifications -e visible false")
        demo("-e command status -e volume hide -e bluetooth hide -e alarm hide")
    }

    private fun shot(name: String) {
        compose.waitForIdle()
        Thread.sleep(900) // let animations and ripples finish
        Env.sh("screencap -p $dir/$name.png")
    }

    /** Widgets inflated into an overlay on the launcher: pinning a real one needs a system dialog. */
    private fun widgetShot(name: String) {
        val ctx = Env.ctx
        val d = ctx.resources.displayMetrics.density
        val wm = ctx.getSystemService(android.view.WindowManager::class.java)
        val box = android.widget.LinearLayout(ctx).apply { orientation = android.widget.LinearLayout.VERTICAL }
        Env.inst.runOnMainSync {
            for ((id, w, h) in listOf(Triple("94:5", 320, 110), Triple("13:28", 320, 150), Triple("2:286", 320, 200))) {
                val size = android.os.Bundle().apply {
                    putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
                    putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
                }
                box.addView(VerseWidget.views(ctx, id, size).apply(ctx, box),
                    android.widget.LinearLayout.LayoutParams((w * d).toInt(), (h * d).toInt()).apply { topMargin = (12 * d).toInt() })
            }
            wm.addView(box, android.view.WindowManager.LayoutParams(
                -2, -2, android.view.WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                android.view.WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, android.graphics.PixelFormat.TRANSLUCENT))
        }
        Thread.sleep(1200)
        Env.sh("screencap -p $dir/site/$name.png")
        Env.inst.runOnMainSync { wm.removeView(box) }
    }

    private fun text(s: String) = compose.onNodeWithText(s)
    private fun label(id: String) = Quran.get(Env.ctx).label(VerseRef.parse(id))

    @Test fun storeScreenshots() {
        assumeTrue(InstrumentationRegistry.getArguments().getString("storeShots") == "1")
        Env.sh("rm -rf $dir"); Env.sh("mkdir -p $dir")
        Env.sh("cmd uimode night no")
        // no "allow" rows on the home screenshot
        Env.sh("appops set ${Env.ctx.packageName} SCHEDULE_EXACT_ALARM allow")
        demoMode()

        // 1. home
        text("آياتي").assertExists()
        shot("1_home")

        // 3. one verse, 4. sharing it as a picture
        val first = Env.store().catalog.verses.first().id
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasContentDescription("شيل"))
        compose.onAllNodesWithText(label(first)).onFirst().performClick()
        compose.onNodeWithContentDescription("شارك").assertExists()
        shot("3_verse")
        compose.onNodeWithContentDescription("شارك").performClick()
        text("شارك الآية كصورة").assertExists()
        Thread.sleep(600) // the sheet slides up
        shot("4_share")
        Env.sh("input keyevent KEYCODE_BACK") // closes the sheet
        compose.waitUntil(5_000) { compose.onAllNodesWithText("شارك الآية كصورة").fetchSemanticsNodes().isEmpty() }
        compose.onNodeWithContentDescription("رجوع").performClick()

        // 5. search by words, 6. pick an ayah and preview how it arrives
        compose.onNodeWithText("أضف آية", useUnmergedTree = true).performClick()
        compose.onNode(hasSetTextAction()).performTextInput("فإني قريب")
        text("آيات فيها «فإني قريب»").assertExists()
        Espresso.closeSoftKeyboard()
        shot("5_search")
        compose.onNode(hasText("البقرة · 186")).performClick()
        text("كده هتوصلك").performScrollTo()
        shot("6_pick")
        compose.onNodeWithContentDescription("رجوع").performClick()
        compose.onNodeWithContentDescription("رجوع").performClick()

        // 7. settings: fixed times (debug builds add a test chip to the interval list)
        compose.onNodeWithContentDescription("الإعدادات").performClick()
        text("مواعيد").performClick()
        text("كل يوم في المواعيد دي").assertExists()
        shot("7_settings")

        // 8. dark theme on the home screen
        text("غامق").performScrollTo().performClick()
        compose.onNodeWithContentDescription("رجوع").performClick()
        text("آياتي").assertExists()
        shot("8_home_dark")

        // 2 (taken last). the pop-up over the home screen
        Env.sh("input keyevent KEYCODE_HOME")
        Thread.sleep(1500)

        // For the website only (docs/img), not the store: a verse notification in the open shade.
        // It goes in shots/site/, which the store commit step (top-level *.png only) leaves out.
        Env.sh("mkdir -p $dir/site")
        Notifier.showVerse(Env.ctx, "93:5")
        Thread.sleep(800)
        Env.sh("cmd statusbar expand-notifications")
        Thread.sleep(1500)
        Env.sh("screencap -p $dir/site/notification.png")
        Env.sh("cmd statusbar collapse")
        Env.ctx.getSystemService(android.app.NotificationManager::class.java).cancelAll()
        Thread.sleep(1200)

        // The widget as a home screen draws it, in both themes, at its default and a bigger size.
        for (night in listOf("no", "yes")) {
            Env.sh("cmd uimode night $night")
            Thread.sleep(1500)
            widgetShot("widget_night_$night")
        }
        Env.sh("cmd uimode night no")
        Thread.sleep(1500)

        Popup.show(Env.ctx, "13:28", "light", 20)
        Thread.sleep(1200)
        Env.sh("screencap -p $dir/2_popup.png")
        Thread.sleep(500)
        Env.sh("am broadcast -a com.android.systemui.demo -e command exit")
    }
}
