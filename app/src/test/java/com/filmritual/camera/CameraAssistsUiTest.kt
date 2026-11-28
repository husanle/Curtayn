package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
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
        compose.onNodeWithTag("advance-mode-toggle").performClick().assertIsOn()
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
    private fun screenshot(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/assist-ui/$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
