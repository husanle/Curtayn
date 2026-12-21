package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.runtime.MutableState
import androidx.compose.ui.geometry.Rect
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
@Config(sdk = [35], qualifiers = "zh-rCN-w412dp-h915dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AdaptiveCameraUiTest {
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
        }
    }
    private fun select(medium: RecordingMedium, model: DigitalCamera? = null, film: Shutter? = null, instant: InstantCamera? = null) {
        compose.runOnIdle {
            state("permitted", false)
            compose.activity.enterCamera(medium, model, film, instant)
            state("permitted", true)
            state("camera", CameraState(ready = true, current = 24, available = setOf(14,24,70,120),
                lensLabels = mapOf(14 to "超广角",24 to "主摄",70 to "长焦 1",120 to "长焦 2"),
                visibility = CameraVisibility(mainFocal = 24),
                lensEquivalents = mapOf(14 to 13.7, 24 to 24.0, 70 to 70.0, 120 to 120.0),
                exposureRange = ExposureDialRange(-9,9,1f/3)))
        }
    }
    private fun check() {
        val strip = compose.onNodeWithTag("lens-row").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val buttons = listOf("native-14", "native-24", "frame-35", "frame-50", "native-70", "native-120").map {
            compose.onNodeWithTag("lens-$it").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        }
        assertTrue(buttons.zipWithNext().all { (left, right) -> left.right <= right.left })
        assertFalse(strip.overlaps(compose.onNodeWithTag("gallery-button").fetchSemanticsNode().boundsInRoot))
        val finder = compose.onNodeWithTag("live-opening").fetchSemanticsNode().boundsInRoot
        if (compose.activity.medium == RecordingMedium.FILM) {
            compose.onNodeWithTag("finder-exposure").assertDoesNotExist()
            compose.onNodeWithTag("exposure-dial").performScrollTo().assertIsDisplayed().assertIsEnabled()
            val deck = compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot
            val ev = compose.onNodeWithTag("exposure-dial").fetchSemanticsNode().boundsInRoot
            assertTrue(deck.contains(ev.center))
            val iso = compose.onNodeWithTag("iso-dial").fetchSemanticsNode().boundsInRoot
            val mode = compose.onNodeWithTag("advance-mode-toggle").fetchSemanticsNode().boundsInRoot
            assertFalse(iso.overlaps(ev)); assertFalse(mode.overlaps(ev))
            assertFalse(finder.overlaps(ev))
        } else {
            compose.onNodeWithTag("exposure-dial").assertDoesNotExist()
            val edge = compose.onNodeWithTag("finder-exposure").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
            assertEquals(finder.right, edge.right, 1f)
            assertTrue(edge.left > finder.center.x)
            if (compose.activity.medium == RecordingMedium.INSTANT) {
                val shutter = compose.onNodeWithTag("instant-shutter").fetchSemanticsNode().boundsInRoot
                val color = compose.onNodeWithTag("instant-dial").fetchSemanticsNode().boundsInRoot
                val mode = compose.onNodeWithTag("instant-mode").fetchSemanticsNode().boundsInRoot
                val plate = compose.onNodeWithTag("instant-control-plate").fetchSemanticsNode().boundsInRoot
                val deck = compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot
                assertEquals(plate.bottom, deck.bottom, 1f)
                assertEquals(compose.activity.instantCamera.plateAspect, plate.width / plate.height, .02f)
                for (button in listOf(shutter, color, mode)) {
                    assertTrue(button.left >= plate.left && button.right <= plate.right)
                    assertTrue(button.top >= plate.top && button.bottom <= plate.bottom)
                    assertEquals(button.width, button.height, 1f)
                }
                assertFalse(shutter.overlaps(mode)); assertFalse(color.overlaps(mode))
            }
        }
        assertTrue("Finder keeps usable space", finder.height >= 120f && finder.width >= 120f)
        val aspect = if (compose.activity.medium == RecordingMedium.INSTANT) compose.activity.instantCamera.format.imageAspect else .75f
        assertEquals(aspect, finder.width / finder.height, .01f)
        for (text in listOf("介质", "设置", "关于")) compose.onNodeWithText(text).assertIsDisplayed()
    }
    private fun screenshot(name: String) {
        val app = compose.activity
        if (app.medium == RecordingMedium.SD) compose.waitUntil(30000) {
            compose.onAllNodesWithTag("asset:duo/${app.digitalCamera.plate}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        if (app.medium == RecordingMedium.INSTANT) compose.waitUntil(30000) {
            compose.onAllNodesWithTag("instant-controls-ready", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.runOnIdle {
        val view = compose.activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        try { view.draw(Canvas(bitmap)); File("build/exposure-ui/$name.png").apply { parentFile?.mkdirs() }.outputStream()
            .use { bitmap.compress(Bitmap.CompressFormat.PNG,100,it) } } finally { bitmap.recycle() }
        val bounds = compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot
        val controls = Bitmap.createBitmap(kotlin.math.ceil(bounds.width).toInt(), kotlin.math.ceil(bounds.height).toInt(), Bitmap.Config.ARGB_8888)
        try {
            val canvas = Canvas(controls); canvas.translate(-bounds.left, -bounds.top); view.draw(canvas)
            File("build/exposure-ui/$name-controls.png").outputStream().use { controls.compress(Bitmap.CompressFormat.PNG,100,it) }
        } finally { controls.recycle() }
    }
    }
    @Test @Config(qualifiers = "zh-rCN-w600dp-h600dp-xhdpi")
    fun instantControlsAreEntirelyVisibleOnASquareDisplay() {
        ready()
        for (model in InstantCamera.entries) {
            select(RecordingMedium.INSTANT, instant = model)
            check()
        }
    }

    @Test @Config(qualifiers = "zh-rCN-w360dp-h792dp-xxhdpi")
    fun wide300WithFiveFocalLengthsShowsTheWholePlate() {
        ready()
        select(RecordingMedium.INSTANT, instant = InstantCamera.WIDE300)
        compose.runOnIdle {
            state("camera", CameraState(ready = true, current = 23, available = setOf(15, 23, 73),
                lensLabels = mapOf(15 to "超广角", 23 to "主摄", 73 to "长焦"),
                visibility = CameraVisibility(mainFocal = 23),
                lensEquivalents = mapOf(15 to 15.2, 23 to 22.9, 73 to 73.1)))
        }
        for (key in listOf("native-15", "native-23", "frame-35", "frame-50", "native-73"))
            compose.onNodeWithTag("lens-$key").assertIsDisplayed()
        val plate = compose.onNodeWithTag("instant-control-plate").fetchSemanticsNode().boundsInRoot
        assertEquals(InstantCamera.WIDE300.plateAspect, plate.width / plate.height, .01f)
        assertEquals(plate.bottom, compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot.bottom, 1f)
        screenshot("wide300-five")
    }

    @Test fun everyAppModelKeepsSeparateControlsAndItsActualFraming() {
        ready()
        for (model in DigitalCamera.entries) { select(RecordingMedium.SD, model = model); check()
            screenshot("digital-${model.name}") }
        for (model in Shutter.entries) { select(RecordingMedium.FILM, film = model); check(); if (model == Shutter.FM2 || model == Shutter.LEICA) screenshot("film-${model.name}") }
        for (model in InstantCamera.entries) { select(RecordingMedium.INSTANT, instant = model); check()
            screenshot("instant-${model.name}") }
    }
    @Test @Config(qualifiers = "zh-rCN-w426dp-h720dp-xhdpi")
    fun shorterPhonesKeepTheOriginalOrderAndMakeOverflowScrollable() {
        ready()
        for (medium in RecordingMedium.entries) { select(medium); check(); compose.onNodeWithTag("controls-scroll").assertExists(); screenshot("short-${medium.name}") }
    }
    @Test @Config(qualifiers = "zh-rCN-w320dp-h568dp-xhdpi")
    fun narrowPhonesKeepControlsAndPhotoFraming() {
        ready()
        for (medium in RecordingMedium.entries) { select(medium); check() }
    }
    @Test fun exposureSwipeKeepsTheOriginalInstantButtonAndColorLogicAndNeverWindsFilm() {
        ready(); select(RecordingMedium.INSTANT, instant = InstantCamera.MINI90)
        val app = compose.activity
        val look = app.instantFilm.key
        for (medium in listOf(RecordingMedium.SD, RecordingMedium.INSTANT)) {
            select(medium, instant = InstantCamera.MINI90)
            compose.runOnIdle { app.changeExposureBias(0f) }
            compose.onNodeWithTag("finder-exposure").performTouchInput {
                swipe(center, center.copy(y = height * .26f), 400)
            }
            compose.runOnIdle { assertTrue(app.exposureBias > .01f) }
            compose.runOnIdle { app.changeExposureBias(0f) }
            compose.onNodeWithTag("finder-exposure").performTouchInput {
                swipe(center, center.copy(y = height * .74f), 400)
            }
            compose.runOnIdle { assertTrue(app.exposureBias < -.01f) }
        }
        compose.runOnIdle { assertEquals(look,app.instantFilm.key); assertTrue(kotlin.math.abs(app.exposureBias) > .01f) }
        compose.onNodeWithTag("instant-mode").performClick()
        compose.onNodeWithText("风格设置").assertIsDisplayed()
        compose.onNodeWithText("完成").performClick()
        for (body in Shutter.entries) {
            select(RecordingMedium.FILM,film=body)
            compose.runOnIdle { app.toggleAutoAdvance(false); app.changeExposureBias(0f) }
            compose.onNodeWithTag("exposure-dial").performTouchInput {
                swipe(center,center+androidx.compose.ui.geometry.Offset(width*.30f,0f),500)
            }
            compose.runOnIdle { assertEquals(Phase.NEEDS_WIND,app.roll.phase); assertTrue(kotlin.math.abs(app.exposureBias) > .01f) }
        }
    }
    @Test fun openingTheAlbumNeverLaunchesAnExternalImageResolverAndEvRestores() {
        ready(); select(RecordingMedium.FILM)
        val app = compose.activity
        while (shadowOf(app).nextStartedActivity != null) { /* discard startup permission intents */ }
        compose.runOnIdle { app.changeExposureBias(1f); app.saveQuickSetup(0, "EV +1"); app.changeExposureBias(0f); app.loadQuickSetup(0) }
        compose.runOnIdle { assertEquals(1f,app.exposureBias,.001f); app.openLast() }
        compose.onNodeWithTag("photo-album").assertIsDisplayed()
        compose.runOnIdle { assertNull(shadowOf(app).nextStartedActivity); assertTrue(app.hardwareShutterBlocked) }
        compose.onNodeWithText("关闭").performClick()
        compose.onNodeWithTag("photo-album").assertDoesNotExist()
        compose.activityRule.scenario.recreate()
        compose.waitUntil(30000) { shadowOf(android.os.Looper.getMainLooper()).idle(); compose.activity.libraryReady }
        compose.runOnIdle { assertFalse(compose.activity.albumOpen); assertEquals(1f,compose.activity.exposureBias,.001f) }
    }
}
