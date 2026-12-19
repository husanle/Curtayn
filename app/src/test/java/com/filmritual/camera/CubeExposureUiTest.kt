package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import androidx.compose.runtime.MutableState
import androidx.compose.ui.geometry.Offset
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

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class CubeExposureUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Suppress("UNCHECKED_CAST")
    private fun <T> state(name: String, value: T) {
        val field = MainActivity::class.java.getDeclaredField(name + "$" + "delegate").apply { isAccessible = true }
        (field.get(compose.activity) as MutableState<T>).value = value
    }
    private fun ready() {
        compose.waitUntil(30000) { compose.activity.libraryReady }
        compose.runOnIdle {
            compose.activity.chooseLanguage(LanguageChoice.CHINESE)
            compose.activity.toggleAudio(false); compose.activity.toggleHaptic(false)
            state("permitted", true)
            state("camera", CameraState(ready = true, current = 24, available = setOf(14,24,70,120),
                lensLabels = mapOf(14 to "超广角",24 to "主摄",70 to "长焦 1",120 to "长焦 2"),
                visibility = CameraVisibility(mainFocal = 24),
                lensEquivalents = mapOf(14 to 13.7, 24 to 24.0, 70 to 70.0, 120 to 120.0),
                exposureRange = ExposureDialRange(-9,9,1f/3)))
        }
    }
    private fun check() {
        compose.onNodeWithTag("lens-row").performScrollTo().assertIsDisplayed()
        val strip = compose.onNodeWithTag("lens-row").fetchSemanticsNode().boundsInRoot
        val buttons = listOf("native-14", "native-24", "frame-35", "frame-50", "native-70", "native-120").map {
            compose.onNodeWithTag("lens-$it").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(buttons.zipWithNext().all { (left, right) -> left.right <= right.left })
        assertFalse(strip.overlaps(compose.onNodeWithTag("gallery-button").fetchSemanticsNode().boundsInRoot))
        compose.onNodeWithTag("exposure-dial").performScrollTo().assertIsDisplayed().assertIsEnabled()
        val ev = compose.onNodeWithTag("exposure-dial").fetchSemanticsNode().boundsInRoot
        val deck = compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot
        val finder = compose.onNodeWithTag("live-opening").fetchSemanticsNode().boundsInRoot
        assertTrue(deck.contains(ev.topLeft) && deck.contains(ev.bottomRight - Offset(.1f,.1f)))
        assertFalse(compose.onNodeWithTag("iso-dial").fetchSemanticsNode().boundsInRoot.overlaps(ev))
        assertFalse(compose.onNodeWithTag("advance-mode-toggle").fetchSemanticsNode().boundsInRoot.overlaps(ev))
        assertFalse(finder.overlaps(ev)); assertTrue(finder.height >= 120f)
        assertEquals(.75f, finder.width / finder.height, .01f)
        for (text in listOf("设置", "关于")) compose.onNodeWithText(text).assertIsDisplayed()
    }
    @Test fun presetsShowTheSourceLensAndRestoreTheNativeSelection() {
        ready()
        val app = compose.activity
        val normal = app.camera
        compose.onNodeWithTag("lens-row").assertIsDisplayed()
        compose.onAllNodesWithText("24mm 裁切").assertCountEquals(2)
        compose.onNodeWithText("13.7mm").assertIsDisplayed()
        for (mm in listOf(35, 50)) {
            compose.runOnIdle { state("camera", normal.copy(framingMm = mm, cropFraction = 24.0 / mm)) }
            compose.onNodeWithText("${mm}mm · 裁切").assertIsDisplayed()
        }
        compose.runOnIdle { state("camera", normal) }
        compose.onNodeWithText("50mm · 裁切").assertDoesNotExist()
        val bounds = compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot
        compose.runOnIdle {
            val view = app.window.decorView
            val bitmap = Bitmap.createBitmap(bounds.width.toInt(), bounds.height.toInt(), Bitmap.Config.ARGB_8888)
            try {
                val canvas = Canvas(bitmap)
                canvas.translate(-bounds.left, -bounds.top)
                view.draw(canvas)
                File("build/update-ui/cube-lenses.png").apply { parentFile?.mkdirs() }.outputStream()
                    .use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally { bitmap.recycle() }
        }
    }

    @Test fun everyMechanicalBodyHasSeparateEvControlsAndEvDoesNotWindFilm() {
        ready()
        val app = compose.activity
        for (body in Shutter.entries) {
            compose.runOnIdle { app.chooseShutter(body); app.toggleAutoAdvance(false); app.changeExposureBias(0f) }
            check()
            compose.onNodeWithTag("exposure-dial").performTouchInput { swipe(center,center+Offset(width*.30f,0f),500) }
            compose.runOnIdle { assertEquals(Phase.NEEDS_WIND,app.roll.phase); assertTrue(kotlin.math.abs(app.exposureBias) > .01f) }
        }
    }
    @Test @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun narrowPhonesKeepTheCameraAndControls() {
        ready()
        for (body in Shutter.entries) { compose.runOnIdle { compose.activity.chooseShutter(body) }; check() }
    }
    @Test fun albumStaysInsideTheAppAndBiasRestores() {
        ready()
        val app = compose.activity
        while (shadowOf(app).nextStartedActivity != null) { }
        compose.runOnIdle { app.changeExposureBias(1f); app.openLast() }
        compose.onNodeWithTag("photo-album").assertIsDisplayed()
        compose.runOnIdle { assertNull(shadowOf(app).nextStartedActivity); assertTrue(app.hardwareShutterBlocked) }
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithTag("photo-album").assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(30000) { shadowOf(android.os.Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle { assertFalse(compose.activity.albumOpen); assertEquals(1f,compose.activity.exposureBias,.001f) }
    }
}
