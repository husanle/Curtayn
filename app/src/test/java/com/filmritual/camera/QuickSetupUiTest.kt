package com.filmritual.camera

import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.test.*
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class QuickSetupUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun savedSlotLoadsTheLookAndManualAdvanceStillRequiresWinding() {
        compose.waitUntil(30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.toggleAutoAdvance(false)
            app.toggleAudio(false)
            app.toggleFilmEdges(true)
            app.quickSetups.save(0, QuickSetup("Street", RecordingMedium.FILM, Shutter.LEICA.name, "kodak-5207-open",
                mapOf("edges" to "false", "audio" to "true", "automatic" to "false", "iso" to "250", "imprintBrightness" to "1.4")))
            app.setContent { MaterialTheme { Column { QuickSetupSlots(app) } } }
        }
        compose.onNodeWithTag("quick-setup:0").assertIsEnabled().performClick()
        compose.runOnIdle {
            assertTrue(app.entered); assertEquals(RecordingMedium.FILM, app.medium)
            assertEquals(Shutter.LEICA, app.shutter)
            assertEquals("kodak-5207-open", app.roll.film.key)
            assertEquals(250, app.filmIso); assertEquals(1.4f, app.imprintBrightness, .001f)
            assertTrue(app.filmEdges); assertFalse(app.audio)
            assertFalse(app.autoAdvance); assertEquals(Phase.NEEDS_WIND, app.roll.phase)
            app.returnToMedia()
            app.quickSetups.save(1, QuickSetup("Missing", RecordingMedium.SD, DigitalCamera.GR3.name, "deleted-user-look"))
        }
        compose.onNodeWithTag("quick-setup:1").performClick()
        compose.runOnIdle { assertFalse(app.entered); assertEquals("配置中的滤镜不可用，请重新保存", app.notice) }
    }
    @Test fun saveOnShootingPageAndHomeCardsReuseSavedCameraAndMediumArt() {
        compose.waitUntil(30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.enterCamera(RecordingMedium.FILM, filmBody = Shutter.LEICA)
        }
        compose.onNodeWithTag("save-quick-setup").assertIsDisplayed()
        for (medium in listOf(RecordingMedium.FILM, RecordingMedium.INSTANT, RecordingMedium.SD)) {
            compose.runOnIdle { app.enterCamera(medium) }
            compose.onNodeWithTag("save-quick-setup").assertIsDisplayed().assertIsEnabled()
            val media = compose.onNodeWithText("介质").fetchSemanticsNode().boundsInRoot
            val settings = compose.onNodeWithText("设置").fetchSemanticsNode().boundsInRoot
            val about = compose.onNodeWithText("关于").fetchSemanticsNode().boundsInRoot
            assertTrue(media.left < settings.left && settings.left < about.left)
            compose.onNodeWithText("Info").assertDoesNotExist()
        }
        compose.runOnIdle { app.enterCamera(RecordingMedium.FILM, filmBody = Shutter.LEICA) }
        compose.onNodeWithTag("save-quick-setup").performClick()
        compose.onNodeWithText("选择配置位置").assertIsDisplayed()
        compose.onNodeWithText("取消").performSemanticsAction(SemanticsActions.OnClick) { it() }
        // Persistence/editor coverage is separate; this test targets the moved entry and saved-reference artwork.
        compose.runOnIdle { app.saveQuickSetup(0, "街拍") }
        compose.runOnIdle {
            assertEquals("街拍", app.quickSetups.slots[0]?.name)
            assertEquals(Shutter.LEICA.name, app.quickSetups.slots[0]?.model)
            assertEquals(app.activeFilm.key, app.quickSetups.slots[0]?.filmKey)
        }
        compose.runOnIdle { app.setContent { MaterialTheme { CameraScreen(app) } } }
        snapshot("shooting-save")
        compose.runOnIdle {
            val digital = app.looks.first { DigitalCamera.GR2 in it.defaultFor }
            app.quickSetups.save(1, QuickSetup("即显", RecordingMedium.INSTANT, InstantCamera.SX70.name, "instant-open-px70"))
            app.quickSetups.save(2, QuickSetup("数码", RecordingMedium.SD, DigitalCamera.GR2.name, digital.film.key))
            app.returnToMedia()
        }
        compose.onNodeWithTag("media-entry-list").performScrollToIndex(RecordingMedium.entries.size)
        snapshot("configuration-cards")
        compose.onNodeWithText("配置").assertIsDisplayed()
        compose.onNodeWithText("常用配置").assertDoesNotExist()
        for (index in 0..2) {
            compose.onNodeWithTag("setup-camera:$index", useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithTag("setup-medium:$index", useUnmergedTree = true).assertIsDisplayed()
        }
        compose.waitUntil(15000) {
            compose.onAllNodes(hasTestTag("asset:duo/instant-cameras/sx70.png") and hasAnyAncestor(hasTestTag("setup-camera:1")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                compose.onAllNodes(hasTestTag("asset:duo/gr2-plate.png") and hasAnyAncestor(hasTestTag("setup-camera:2")), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNode(hasTestTag("asset:duo/gr2-plate.png") and hasAnyAncestor(hasTestTag("setup-camera:2")), useUnmergedTree = true).assertIsDisplayed()
        compose.onNode(hasTestTag("asset:duo/sd-cf-stack.png") and hasAnyAncestor(hasTestTag("setup-medium:2")), useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("quick-setup:3").assertIsNotEnabled()
        snapshot("configuration-cards")
        compose.onNodeWithText("数码").performClick()
        compose.runOnIdle { assertTrue(app.entered); assertEquals(DigitalCamera.GR2, app.digitalCamera) }
    }
    private fun snapshot(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try {
            view.draw(Canvas(bitmap))
            File("build/config-ui/$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        } finally { bitmap.recycle() }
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
