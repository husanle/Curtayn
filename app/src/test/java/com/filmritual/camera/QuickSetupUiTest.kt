package com.filmritual.camera

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
class QuickSetupUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun savedSlotLoadsTheLookAndManualAdvanceStillRequiresWinding() {
        compose.waitUntil(30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.toggleAutoAdvance(false)
            app.quickSetups.save(0, QuickSetup("Street", RecordingMedium.FILM, Shutter.LEICA.name, "kodak-5207-open",
                mapOf("automatic" to "false", "iso" to "250", "imprintBrightness" to "1.4")))
            app.setContent { MaterialTheme { Column { QuickSetupSlots(app) } } }
        }
        compose.onNodeWithTag("quick-setup:0").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertTrue(app.entered); assertEquals(RecordingMedium.FILM, app.medium)
            assertEquals(Shutter.LEICA, app.shutter)
            assertEquals("kodak-5207-open", app.roll.film.key)
            assertEquals(250, app.filmIso); assertEquals(1.4f, app.imprintBrightness, .001f)
            assertFalse(app.autoAdvance); assertEquals(Phase.NEEDS_WIND, app.roll.phase)
            app.returnToMedia()
            app.quickSetups.save(1, QuickSetup("Missing", RecordingMedium.SD, DigitalCamera.GR3.name, "deleted-user-look"))
        }
        compose.onNodeWithTag("quick-setup:1").performClick()
        compose.runOnIdle { assertFalse(app.entered); assertEquals("配置中的滤镜不可用，请重新保存", app.notice) }
    }
    @Test fun starButtonUpdatesSortingAndPersistsAcrossActivityRecreation() {
        compose.waitUntil(30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle {
            app.setContent { MaterialTheme { Column {
                LookStar(app.lookArrangement, "kodak-5207-open")
            } } }
        }
        compose.onNodeWithTag("star:kodak-5207-open").performClick()
        compose.runOnIdle {
            assertTrue(app.lookArrangement.starred("kodak-5207-open"))
            assertEquals("kodak-5207-open", app.lookArrangement.sort(app.films, Film::key).first().key)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(30000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle { assertTrue(compose.activity.lookArrangement.starred("kodak-5207-open")) }
    }
}
