package com.filmritual.camera

import android.app.Activity
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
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
class ClassicCubeUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun deleteLoadedCubeFallsBackAndSurvivesRestart() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val initial = compose.activity
        val source = File(initial.cacheDir, "Deletable.cube").apply { writeText("LUT_1D_SIZE 2\n0 0 0\n1 1 1\n") }
        kotlinx.coroutines.runBlocking { CustomCubeLibrary(initial).apply { load() }.importFiles(listOf(Uri.fromFile(source))) }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) { shadowOf(Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        val app = compose.activity
        val film = app.films.single { it.label == "Deletable" }
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE); app.toggleAutoAdvance(true)
            app.inspectFilm(film); app.load(); app.inspectFilm(film)
            app.setContent { MaterialTheme { Box(Modifier.fillMaxSize()) { FilmDeck(app) {}; DeleteCubeDialog(app) } } }
        }
        compose.onNodeWithTag("delete-${film.key}").performClick()
        compose.onNodeWithText("删除 CUBE").assertIsDisplayed()
        compose.onNodeWithTag("cube-delete-confirm").performClick()
        compose.waitUntil(timeoutMillis = 30000) { shadowOf(Looper.getMainLooper()).idle(); !app.deleteCubeBusy && app.cubeInput(film) == null }
        compose.runOnIdle {
            assertEquals(Film.EKTAR.key, app.roll.film.key)
            assertEquals(Phase.ARMED, app.roll.phase)
            assertTrue(source.isFile)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) { shadowOf(Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle { assertFalse(compose.activity.films.any { it.key == film.key }) }
    }

    @Test fun blockedCubeTapShowsExplanation() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val initial = compose.activity
        val source = File(initial.cacheDir, "LogInput.cube").apply { writeText("#INPUTGAMMA N-Log\n" + identityCube) }
        kotlinx.coroutines.runBlocking {
            CustomCubeLibrary(initial).apply { load() }.importFiles(listOf(Uri.fromFile(source)))
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) {
            shadowOf(Looper.getMainLooper()).idle(); compose.activity.libraryReady
        }
        val app = compose.activity
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.inspectFilm(app.films.single { it.label == "LogInput" })
            app.setContent { MaterialTheme { CubeInputHelpDialog(app) } }
        }
        compose.onNodeWithText("输入适配说明").assertIsDisplayed()
        compose.onNodeWithText("明白").performClick()
        compose.runOnIdle { assertNull(app.cubeInputHelp) }
    }

    @Test fun systemFilePickerLoadsCustomCubeAndSelectionSurvivesRestart() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        compose.runOnIdle { compose.activity.chooseLanguage(LanguageChoice.CHINESE) }
        compose.onNodeWithText(compose.activity.getString(R.string.app_name)).assertIsDisplayed()
        compose.onNodeWithText("选择记录介质").assertDoesNotExist()
        screenshot("classic-camera")
        val app = compose.activity
        val source = File(app.cacheDir, "MyWarm.CUBE").apply { writeText(identityCube) }
        compose.runOnIdle {
            app.inspectFilm(app.roll.film)
            app.setContent { MaterialTheme { Box(Modifier.fillMaxSize().background(ink)) { FilmDeck(app) {}; CubeImportDialog(app) } } }
        }
        compose.onNodeWithText("导入 CUBE").performClick()
        compose.runOnIdle {
            val launched = checkNotNull(shadowOf(app).nextStartedActivityForResult)
            assertEquals(Intent.ACTION_OPEN_DOCUMENT, launched.intent.action)
            assertTrue(launched.intent.getBooleanExtra(Intent.EXTRA_ALLOW_MULTIPLE, false))
            assertTrue(app.activityResultRegistry.dispatchResult(launched.requestCode, Activity.RESULT_OK,
                Intent().setData(Uri.fromFile(source))))
            assertTrue("File-picker callback did not start import", app.importingCubes || app.cubeImportReport != null)
        }
        compose.waitUntil(timeoutMillis = 30000) {
            shadowOf(Looper.getMainLooper()).idle()
            !app.importingCubes && app.cubeImportReport != null
        }
        compose.onNodeWithText("CUBE 导入结果").assertIsDisplayed()
        compose.onNodeWithText("完成").performClick()
        compose.onNodeWithText("我的 CUBE").assertIsDisplayed()
        compose.onNodeWithText("CUBE 强度").assertIsDisplayed()
        compose.onNodeWithText("附加颗粒").assertIsDisplayed()
        compose.onNodeWithTag("cube-strength").performSemanticsAction(SemanticsActions.SetProgress) { it(.5f) }
        compose.onNodeWithTag("cube-grain").performSemanticsAction(SemanticsActions.SetProgress) { it(.2f) }
        compose.runOnIdle { assertEquals(.5f, app.cubeStrength, .01f); assertEquals(.2f, app.cubeGrain, .01f) }
        screenshot("classic-cube-picker")
        compose.onNodeWithText("装卷").performClick()
        compose.runOnIdle {
            assertNull(app.picker)
            assertEquals("MyWarm", app.roll.film.label)
            assertTrue(app.autoAdvance)
            assertEquals(Phase.ARMED, app.roll.phase)
            assertTrue(source.delete())
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.activity.libraryReady
        }
        compose.runOnIdle {
            assertEquals("MyWarm", compose.activity.roll.film.label)
            assertEquals(.5f, compose.activity.cubeStrength, .01f)
            assertEquals(.2f, compose.activity.cubeGrain, .01f)
        }
        compose.onNodeWithText("MyWarm").assertIsDisplayed()
        screenshot("classic-cube-restored")
    }

    private fun screenshot(name: String) {
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val image = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(image))
                File("build/classic-cube-ui/$name.png").apply { parentFile?.mkdirs() }.outputStream().use {
                    image.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            } finally { image.recycle() }
        }
    }
}
