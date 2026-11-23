package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FilmDeckUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    @Test fun kodakCombinesOriginalAndCreatorVersionsAndGloamCinemaHasArtwork() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val app = compose.activity
        val portra = app.films.single { it.key == "kodak-portra-400" }
        val creator = app.films.first { app.metadata(it)?.curator?.startsWith("GLOAM") == true && app.filmGroupKey(it) == "kodak-gold-200" }
        val cinema = app.films.first { app.metadata(it)?.curator?.startsWith("GLOAM") == true && it.label == "250D +1" }
        assertFalse(app.films.map(app::filmBrand).any { it.contains("GLOAM", true) || it == "柯达风格" })
        assertEquals("Kodak", app.filmBrand(creator))
        assertEquals("Kodak", app.filmBrand(cinema))
        assertTrue(app.films.count { app.filmGroupKey(it) == app.filmGroupKey(portra) } > 1)
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.inspectFilm(portra)
            app.setContent { MaterialTheme { Box(Modifier.fillMaxSize().background(ink)) { FilmDeck(app) {} } } }
        }
        compose.onNodeWithText("Kodak").assertIsDisplayed()
        compose.onNodeWithTag("film-stock-list").performScrollToNode(hasText("Gold 200"))
        compose.onNodeWithText("Gold 200").performClick()
        compose.onNodeWithText("选择版本").assertIsDisplayed()
        val creatorLabel = app.filmVariantLabel(creator)
        compose.onNodeWithTag("film-version-list").performScrollToNode(hasText(creatorLabel))
        compose.onNodeWithText(creatorLabel).assertIsDisplayed()
        screenshot("film-kodak-versions")
        compose.onNodeWithText(creatorLabel).performClick()
        compose.runOnIdle { assertEquals(creator.key, app.picker?.key); app.inspectFilm(cinema) }
        compose.onNodeWithTag("film-stock-list").performScrollToNode(hasText("250D / 5207"))
        compose.waitUntil(timeoutMillis = 15000) {
            compose.onAllNodesWithContentDescription(cinema.label + " · 自定义", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.onNodeWithContentDescription(cinema.label + " · 自定义", useUnmergedTree = true).assertIsDisplayed()
        screenshot("film-kodak-250d")
    }

    private fun screenshot(name: String) {
        compose.runOnIdle {
            val view = ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView ?: compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                File("build/duo-ui/$name.png").apply { parentFile?.mkdirs() }.outputStream().use {
                    bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)
                }
            } finally { bitmap.recycle() }
        }
    }
}
