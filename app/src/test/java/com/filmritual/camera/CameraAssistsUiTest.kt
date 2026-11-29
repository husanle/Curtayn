package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CameraAssistsUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun dateBrightnessSliderUpdatesAndPersistsAcrossRestart() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            assertEquals(1f, app.imprintBrightness, 0f)
            assertEquals(-.02f, app.imprintOffsetX, 0f)
            assertEquals(-.02f, app.imprintOffsetY, 0f)
            app.chooseImprint(ImprintStyle.SOFT_DOT)
            app.setContent { MaterialTheme { Column(Modifier.fillMaxSize().background(ink).verticalScroll(rememberScrollState())) {
                ImprintSettings(app)
            } } }
        }
        compose.onNodeWithTag("imprint-brightness").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.45f) }
        compose.onNodeWithText("时间戳亮度 45%").assertIsDisplayed()
        compose.runOnIdle { assertEquals(.45f, app.imprintBrightness, .001f) }
        compose.onNodeWithTag("imprint-brightness")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1.6f) }
        compose.onNodeWithText("时间戳亮度 160%").assertIsDisplayed()
        compose.onNodeWithTag("imprint-offset-x").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(-.035f) }
        compose.onNodeWithTag("imprint-offset-y").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.01f) }
        compose.onNodeWithText("恢复默认位置").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals(DEFAULT_IMPRINT_OFFSET, app.imprintOffsetX, 0f)
            assertEquals(DEFAULT_IMPRINT_OFFSET, app.imprintOffsetY, 0f)
        }
        compose.onNodeWithTag("imprint-offset-x").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(-.035f) }
        compose.onNodeWithTag("imprint-offset-y").performScrollTo()
            .performSemanticsAction(SemanticsActions.SetProgress) { it(.01f) }
        screenshot("date-brightness")
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) { shadowOf(Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle {
            assertEquals(1.6f, compose.activity.imprintBrightness, .001f)
            assertEquals(-.035f, compose.activity.imprintOffsetX, .0001f)
            assertEquals(.01f, compose.activity.imprintOffsetY, .0001f)
        }
        assertEquals("Date imprint brightness", translate("时间戳亮度", UiLanguage.EN))
    }

    @Test fun referenceSelectorAndHorizonTogglePersistAcrossRestart() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            assertTrue(app.autoAdvance)
            app.toggleAutoAdvance(false)
            app.setContent { MaterialTheme { Column(Modifier.fillMaxSize().background(ink)) {
                MechanicalDeck(app, null) {}
                HorizonToggle(app)
            } } }
        }
        compose.onNodeWithTag("advance-mode-toggle").assertIsOff()
        screenshot("selector-manual")
        val resting = snapshot()
        compose.mainClock.autoAdvance = false
        val held: Bitmap
        try {
            compose.onNodeWithTag("advance-mode-toggle").performTouchInput { down(center) }
            compose.mainClock.advanceTimeBy(240)
            held = snapshot()
            screenshot("selector-held")
            compose.onNodeWithTag("advance-mode-toggle").performTouchInput { up() }
            compose.mainClock.advanceTimeBy(700)
        } finally { compose.mainClock.autoAdvance = true }
        assertTrue("Holding the M/A selector must not draw a rectangular touch highlight", resting.sameAs(held))
        compose.onNodeWithTag("advance-mode-toggle").assertIsOn()
        compose.runOnIdle { assertEquals(Phase.ARMED, app.roll.phase) }
        screenshot("selector-auto")
        compose.onNodeWithTag("advance-mode-toggle").performClick().assertIsOff()
        compose.runOnIdle { assertEquals(Phase.NEEDS_WIND, app.roll.phase) }
        compose.onNodeWithTag("advance-mode-toggle").performClick()
        compose.onNodeWithTag("horizon-toggle").assertIsOn().performClick().assertIsOff()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) { shadowOf(Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle {
            assertTrue(compose.activity.autoAdvance)
            assertEquals(Phase.ARMED, compose.activity.roll.phase)
            assertFalse(compose.activity.horizonEnabled)
            compose.activity.setContent { MaterialTheme { Column(Modifier.fillMaxSize().background(ink)) {
                for (reading in listOf(HorizonReading(0f, 0f), HorizonReading(15f, 15f), HorizonReading(90f, 0f))) {
                    Box(Modifier.fillMaxWidth().height(180.dp)) { HorizonOverlay(reading, Modifier.fillMaxSize()) }
                }
            } } }
        }
        screenshot("horizon-guide")
    }
    private fun snapshot(): Bitmap = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        bitmap
    }
    private fun screenshot(name: String) {
        val bitmap = snapshot()
        File("build/assist-ui/$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
