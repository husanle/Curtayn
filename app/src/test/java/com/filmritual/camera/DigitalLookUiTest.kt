package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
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
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DigitalLookUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun cameraDefaultFreeChoiceRememberedAndBlockedTapExplained() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val app = compose.activity
        val foreign = app.looks.first { it.medium == RecordingMedium.FILM && !it.needsAdapter }
        val blocked = app.looks.first { it.needsAdapter }
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.enterCamera(RecordingMedium.SD, DigitalCamera.GR2)
            assertTrue(app.metadata(app.digitalFilm!!)!!.defaultFor.contains(DigitalCamera.GR2))
            app.chooseDigitalLook(foreign)
            assertEquals(foreign.film, app.digitalFilm)
            app.enterCamera(RecordingMedium.SD, DigitalCamera.M9)
            assertTrue(app.metadata(app.digitalFilm!!)!!.defaultFor.contains(DigitalCamera.M9))
            app.enterCamera(RecordingMedium.SD, DigitalCamera.GR2)
            assertEquals(foreign.film, app.digitalFilm)
            app.setContent { MaterialTheme { Column { DigitalLookDeck(app); InputHelpDialog(app) } } }
        }
        compose.onNodeWithText("全部 CUBE").assertIsDisplayed().performClick()
        compose.onNodeWithText("机型推荐").assertIsDisplayed().performClick()
        compose.onNodeWithText("我的导入").assertIsDisplayed().performClick()
        compose.runOnIdle { app.chooseDigitalLook(blocked) }
        compose.onNodeWithText("输入适配说明").assertIsDisplayed()
        compose.onNodeWithText("明白").performClick()
        compose.runOnIdle {
            assertNull(app.inputHelp)
            assertEquals(foreign.film, app.digitalFilm)
            val view = app.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bitmap))
            File("build/duo-ui/digital-cube-scopes.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}
