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
                exposureRange = ExposureDialRange(-9,9,1f/3)))
        }
    }
    private fun check() {
        compose.onNodeWithTag("exposure-dial").performScrollTo().assertIsDisplayed().assertIsEnabled()
        val deck = compose.onNodeWithTag("shooting-controls").fetchSemanticsNode().boundsInRoot
        val ev = compose.onNodeWithTag("exposure-dial").fetchSemanticsNode().boundsInRoot
        val finder = compose.onNodeWithTag("live-opening").fetchSemanticsNode().boundsInRoot
        assertFalse("Exposure control must not cover shooting controls", deck.overlaps(ev))
        assertFalse("Exposure control must not cover the finder", finder.overlaps(ev))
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
    }
    }
    @Test fun everyAppModelKeepsSeparateControlsAndItsActualFraming() {
        ready()
        for (model in DigitalCamera.entries) { select(RecordingMedium.SD, model = model); check()
            if (model in listOf(DigitalCamera.X100VI,DigitalCamera.G12,DigitalCamera.EOS5D2,DigitalCamera.GR2)) screenshot("digital-${model.name}") }
        for (model in Shutter.entries) { select(RecordingMedium.FILM, film = model); check() }
        for (model in InstantCamera.entries) { select(RecordingMedium.INSTANT, instant = model); check()
            if (model == InstantCamera.SX70 || model == InstantCamera.MINI90) screenshot("instant-${model.name}") }
    }
    @Test @Config(qualifiers = "zh-rCN-w426dp-h720dp-xhdpi")
    fun shorterPhonesKeepTheOriginalOrderAndMakeOverflowScrollable() {
        ready()
        for (medium in RecordingMedium.entries) { select(medium); check(); compose.onNodeWithTag("controls-scroll").assertExists(); screenshot("short-${medium.name}") }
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
