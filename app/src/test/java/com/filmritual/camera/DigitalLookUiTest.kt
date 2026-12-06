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
    @Test fun managerDeletesAcrossMediaInOneBatchAndKeepsSourceFiles() {
        compose.waitUntil(30000) { compose.activity.libraryReady }
        val initial=compose.activity
        val first=File(initial.cacheDir,"ManageFilm.cube").apply{writeText("LUT_1D_SIZE 2\n0 0 0\n1 1 1\n")}
        val second=File(initial.cacheDir,"ManageDigital.cube").apply{writeText("LUT_1D_SIZE 2\n0.1 0 0\n1 0.9 1\n")}
        kotlinx.coroutines.runBlocking {
            val lib=LutLibrary(initial).apply{load()}
            lib.importDocuments(listOf(android.net.Uri.fromFile(first)),RecordingMedium.FILM)
            lib.importDocuments(listOf(android.net.Uri.fromFile(second)),RecordingMedium.SD)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(30000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();compose.activity.libraryReady }
        val app=compose.activity
        val imports=app.looks.filter{it.imported}
        assertEquals(2,imports.size)
        val builtinKeys=app.looks.filter{!it.imported}.map{it.film.key}.toSet()
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE);app.showLutManager(true)
            app.setContent { CurtaynTheme(androidx.compose.material3.darkColorScheme(surface=deck,onSurface=paper)) {
                ImportedLutManager(app);DeleteCubeDialog(app)
            } }
        }
        compose.onNodeWithText("全选").performClick()
        compose.onNodeWithText("删除所选 (2)").performClick()
        compose.onNodeWithTag("cube-delete-confirm").performClick()
        compose.waitUntil(30000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle();!app.deleteCubeBusy && app.looks.none{it.imported} }
        compose.runOnIdle {
            assertTrue(first.isFile);assertTrue(second.isFile)
            assertTrue(app.looks.map{it.film.key}.containsAll(builtinKeys))
            app.requestCubeDeletes(listOf(app.looks.first{!it.imported}.film))
            assertNull(app.cubeToDelete)
        }
        compose.onNodeWithText("还没有导入的 LUT").assertIsDisplayed()
    }
    @Test fun deletingLoadedUserCubeReturnsToUsableFilmAndPersists() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val initial = compose.activity
        val source = File(initial.cacheDir, "Deletable.cube").apply { writeText("LUT_1D_SIZE 2\n0 0 0\n1 1 1\n") }
        kotlinx.coroutines.runBlocking {
            LutLibrary(initial).apply { load() }.importDocuments(listOf(android.net.Uri.fromFile(source)), RecordingMedium.FILM)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        val app = compose.activity
        val film = app.films.single { it.label == "Deletable" }
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.toggleAutoAdvance(true)
            app.inspectFilm(film); app.load(); app.inspectFilm(film)
            assertEquals(film.key, app.roll.film.key)
            app.setContent { MaterialTheme { Column { FilmDeck(app) {}; DeleteCubeDialog(app) } } }
        }
        compose.onNodeWithTag("delete-${film.key}").performClick()
        compose.onNodeWithText("删除 CUBE").assertIsDisplayed()
        compose.onNodeWithTag("cube-delete-confirm").performClick()
        compose.waitUntil(timeoutMillis = 30000) {
            org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
            !app.deleteCubeBusy && app.metadata(film) == null
        }
        compose.runOnIdle {
            assertEquals(Film.EKTAR.key, app.roll.film.key)
            assertEquals(Phase.ARMED, app.roll.phase)
            assertTrue(source.isFile)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle { assertFalse(compose.activity.looks.any { it.film.key == film.key }) }
    }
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
