package com.filmritual.camera

import android.graphics.*
import android.widget.ImageView
import android.widget.FrameLayout
import androidx.compose.runtime.MutableState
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
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h800dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InstantCameraUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Suppress("UNCHECKED_CAST")
    private fun <T> state(app: MainActivity, name: String, value: T) {
        val field = MainActivity::class.java.getDeclaredField(name + "$" + "delegate").apply { isAccessible = true }
        (field.get(app) as MutableState<T>).value = value
    }
    @Test fun instaxCanChooseWarm690FromPolaroidAndKeepItAcrossCameraChanges() {
        compose.waitUntil(30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle {
            app.chooseLanguage(LanguageChoice.CHINESE)
            app.enterCamera(RecordingMedium.INSTANT, instantModel = InstantCamera.WIDE300)
            app.inspectFilm(app.activeFilm)
        }
        compose.onNodeWithText("Polaroid").performScrollTo().performClick()
        compose.onNodeWithTag("film-stock-list").performScrollToNode(hasText("690"))
        compose.onNodeWithText("690").performClick()
        compose.onNodeWithTag("film-version-list").performScrollToNode(hasText("690 Warm", substring = true))
        compose.onNodeWithText("690 Warm", substring = true).performClick()
        compose.onNodeWithText("装相纸").performScrollTo().performClick()
        compose.runOnIdle {
            assertEquals("instant-open-690-warm", app.instantFilm.key)
            app.chooseInstantCamera(InstantCamera.SX70)
            assertEquals("instant-open-px70", app.instantFilm.key)
            app.chooseInstantCamera(InstantCamera.WIDE300)
            assertEquals("instant-open-690-warm", app.instantFilm.key)
        }
    }

    @Test fun instantShelfAndFiveRealCameraLayoutsUseMatchedPapersAndDefaults() {
        compose.waitUntil(timeoutMillis = 30000) { compose.activity.libraryReady }
        val app = compose.activity
        compose.runOnIdle { app.chooseLanguage(LanguageChoice.CHINESE) }
        compose.onNodeWithText("拍立得", useUnmergedTree = true).performClick()
        compose.onNodeWithText("Fujifilm · instax mini 90").assertIsDisplayed()
        compose.onNodeWithTag("camera-model-list").performScrollToNode(hasText("Polaroid · Polaroid SX-70"))
        compose.onNodeWithText("Polaroid · Polaroid SX-70").performClick()
        compose.runOnIdle {
            state(app, "permitted", true)
            state(app, "camera", CameraState(ready = true, current = 23, available = setOf(23), canSwitchCamera = true,
                lensLabels = mapOf(23 to "主摄")))
            app.chooseImprint(ImprintStyle.SOFT_DOT)
            val image = ImageView(app).apply {
                scaleType = ImageView.ScaleType.CENTER_CROP
                val reference = System.getenv("DUO_UI_REFERENCE")?.let(::File)
                val source = if (reference?.isFile == true) BitmapFactory.decodeFile(reference.absolutePath,
                    BitmapFactory.Options().apply { inSampleSize = 4 }) else Bitmap.createBitmap(640, 800, Bitmap.Config.ARGB_8888).apply {
                    eraseColor(Color.rgb(142, 173, 180)); val c = Canvas(this)
                    c.drawRect(80f, 160f, 560f, 800f, Paint().apply { color = Color.rgb(199, 154, 95) })
                    for (row in 0..3) for (col in 0..3) c.drawRect(110f + col * 110, 200f + row * 150,
                        170f + col * 110, 280f + row * 150, Paint().apply { color = Color.rgb(52, 65, 62) })
                }
                // A test-only sample view stands in for a real CameraX surface; never shipped in the app.
                val degrees = if (reference?.isFile == true) androidx.exifinterface.media.ExifInterface(reference.absolutePath).rotationDegrees else 0
                val upright = if (degrees == 0) source else Bitmap.createBitmap(source, 0, 0, source.width, source.height,
                    Matrix().apply { postRotate(degrees.toFloat()) }, true)
                setImageBitmap(Bitmap.createBitmap(upright, 0, 0, upright.width, (upright.height * .72f).toInt()))
            }
            app.preview.addView(image, FrameLayout.LayoutParams(-1, -1))
        }
        for (model in InstantCamera.entries) {
            compose.runOnIdle { app.chooseInstantCamera(model) }
            compose.waitUntil(timeoutMillis = 30000) {
                compose.onAllNodesWithTag("instant-controls-ready").fetchSemanticsNodes().isNotEmpty()
            }
            compose.onNodeWithTag("instant-shutter").assertIsDisplayed()
            compose.onNodeWithTag("camera-facing-toggle").assertIsDisplayed()
            compose.onNodeWithTag("instant-dial").assertIsDisplayed()
            val panel = compose.onNodeWithTag("instant-control-plate").fetchSemanticsNode().boundsInRoot
            val release = compose.onNodeWithTag("instant-shutter").fetchSemanticsNode().boundsInRoot
            val wheel = compose.onNodeWithTag("instant-dial").fetchSemanticsNode().boundsInRoot
            val deck = compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot
            assertEquals("No footer below ${model.title}", deck.bottom, panel.bottom, 1f)
            assertEquals(model.plateAspect, panel.width / panel.height, .02f)
            assertTrue("Right-hand release for ${model.title}", release.center.x > panel.center.x)
            assertTrue("Color wheel on the left for ${model.title}", wheel.center.x < panel.center.x)
            compose.onNodeWithTag("asset:${model.artwork}").assertDoesNotExist()
            compose.onNodeWithText("拨动色彩环 · 点击选相纸").assertDoesNotExist()
            compose.runOnIdle { assertEquals(model.defaultLook, app.instantFilm.key) }
            val opening = compose.onNodeWithTag("live-opening").fetchSemanticsNode().boundsInRoot
            assertEquals(model.format.imageAspect, opening.width / opening.height, .008f)
            screenshot(model.asset)
        }
        compose.onNodeWithTag("instant-model").performClick()
        compose.onNodeWithTag("instant-paper-menu").assertIsDisplayed().performClick()
        compose.runOnIdle { assertNotNull(app.picker); app.cancelPicker() }
        val beforeDial = app.instantFilm.key
        compose.onNodeWithTag("instant-dial").performTouchInput {
            swipe(center, center + androidx.compose.ui.geometry.Offset(width * .43f, 0f), 420)
        }
        compose.runOnIdle { assertNotEquals(beforeDial, app.instantFilm.key); assertNull(app.picker) }
        compose.onNodeWithTag("instant-dial").performClick()
        compose.runOnIdle { assertNotNull(app.picker); app.cancelPicker() }
        compose.onNodeWithTag("instant-mode").performClick()
        compose.onNodeWithText("风格设置").assertIsDisplayed()
        compose.onNodeWithText("完成").performClick()
        compose.runOnIdle {
            app.chooseInstantCamera(InstantCamera.SX70)
            val warm = app.looks.single { it.film.key == "instant-open-px70-warm" }
            app.inspectFilm(warm.film); app.load()
            app.chooseInstantCamera(InstantCamera.MINI90)
            app.chooseInstantCamera(InstantCamera.SX70)
            assertEquals(warm.film.key, app.instantFilm.key)
        }
        compose.activityRule.scenario.recreate()
        compose.waitUntil(timeoutMillis = 30000) { shadowOf(android.os.Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle {
            assertEquals(InstantCamera.SX70, compose.activity.instantCamera)
            assertEquals("instant-open-px70-warm", compose.activity.instantFilm.key)
        }
    }
    private fun screenshot(name: String) = compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        File("build/instant-ui/camera-$name.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}
