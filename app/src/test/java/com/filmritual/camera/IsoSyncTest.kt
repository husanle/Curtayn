package com.filmritual.camera

import androidx.compose.ui.geometry.Offset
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
class IsoSyncTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun start(): MainActivity {
        val app = compose.activity
        compose.waitUntil(30000) { app.libraryReady }
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.toggleAudio(false)
            app.toggleHaptic(false)
            app.chooseIso(100)
        }
        return app
    }

    @Test fun physicalGesturesSettingsAndRenderStayInSyncAfterRestart() {
        val app = start()
        val dial = compose.onNodeWithTag("iso-dial").performScrollTo()
        val initial = app.currentRender().grain
        dial.performTouchInput { swipe(center, center - Offset(0f,height * .25f), 250) }
        compose.runOnIdle {
            assertEquals(200, app.filmIso)
            assertEquals(200, app.currentRender().iso)
            assertTrue(app.currentRender().grain.strength > initial.strength)
            assertTrue(app.currentRender().grain.size > initial.size)
        }
        compose.onNodeWithTag("roll-iso").assertTextEquals("ISO 200")
        compose.onNodeWithText("设置").performClick()
        compose.onNodeWithText("ISO").performClick()
        compose.onNodeWithTag("iso-current").assertTextEquals("ISO 200 ▾")
        compose.onNodeWithTag("iso-up").performClick()
        compose.onNodeWithTag("iso-current").assertTextEquals("ISO 250 ▾").performClick()
        compose.onNodeWithText("800").performScrollTo().performClick()
        compose.onNodeWithTag("iso-current").assertTextEquals("ISO 800 ▾")
        compose.onNodeWithText("成片").performScrollTo().performClick()
        compose.onNodeWithTag("iso-down").performScrollTo().performClick()
        compose.onNodeWithTag("iso-current").assertTextEquals("ISO 640 ▾")
        compose.onNodeWithText("完成").performClick()
        dial.assert(hasContentDescription("640", substring = true))
        dial.performTouchInput { swipe(center, center - Offset(width * .25f,0f), 250) }
        compose.onNodeWithTag("roll-iso").assertTextEquals("ISO 320")
        dial.performTouchInput { click(center) }
        compose.onNodeWithText("1600").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(1600,app.currentRender().iso) }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(30000) { compose.activity.libraryReady }
        compose.runOnIdle { assertEquals(1600,compose.activity.currentRender().iso) }
    }

    @Test fun grainCanBeMutedAndReenabledWithoutResettingIso() {
        val app = start()
        compose.runOnIdle { app.adjustLabGrain(0f) }
        compose.onNodeWithTag("iso-dial").performScrollTo().performTouchInput {
            swipe(center - Offset(0f,height*.38f), center + Offset(width*.2f,-height*.31f), 250)
        }
        compose.runOnIdle {
            assertTrue(app.filmIso > 100)
            assertEquals(0f, app.currentRender().grain.strength, 0f)
        }
        val iso = app.filmIso
        compose.onNodeWithTag("roll-iso").performClick()
        compose.onNodeWithTag("iso-enable-grain").performClick()
        compose.runOnIdle {
            assertEquals(iso, app.filmIso)
            assertTrue(app.currentRender().grain.strength > 0f)
        }
    }

    @Test fun importedCubeActivatesGrainOnFirstIsoChangeButRespectsExplicitZero() {
        val app = start()
        compose.runOnIdle {
            app.inspectFilm(Film.EKTAR.copy(key = "cube-local", iso = 100))
            app.load()
            assertTrue(app.roll.film.isCustomCube)
            assertEquals(0f, app.currentRender().grain.strength, 0f)
            app.stepIso(1)
            assertEquals(125, app.currentRender().iso)
            assertTrue(app.currentRender().grain.strength > 0f)
            app.adjustLabGrain(.4f)
            app.chooseIso(400)
            assertEquals(.4f, app.currentRender().grainAmount, .001f)
            app.adjustLabGrain(0f)
            app.chooseIso(800)
            assertEquals(0f, app.currentRender().grain.strength, 0f)
        }
    }
}
