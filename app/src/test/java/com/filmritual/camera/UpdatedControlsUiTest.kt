package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h760dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class UpdatedControlsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun framingAndCamerasHaveSeparateControlsEvenAtTheSameFocalNumber() {
        var native: Int? = null
        var framed: Int? = null
        val state = CameraState(available = setOf(14, 24, 50), current = 24,
            lensLabels = mapOf(14 to "超广角", 24 to "主摄", 50 to "长焦"),
            visibility = CameraVisibility(mainFocal = 24), lensEquivalents = mapOf(14 to 14.0, 24 to 24.4, 50 to 50.0))
        compose.setContent { MaterialTheme { LensBar(state, true, { native = it }, onFraming = { framed = it }) } }
        compose.onNodeWithContentDescription("35 · 24.4mm 裁切").assertIsDisplayed().performClick()
        assertEquals(35, framed)
        assertNull(native)
        compose.onNodeWithContentDescription("50 · 50mm").performClick()
        assertEquals(50, framed)
        compose.onNodeWithContentDescription("远摄 · 50mm").performClick()
        assertEquals(50, native)
    }

    @Test fun fourNativeLensesAreExpandedAndTheOpenAlbumIsAnAccessibleButton() {
        var selected: Int? = null; var opened = 0
        val state = CameraState(available = setOf(14, 24, 70, 120), current = 24,
            lensLabels = mapOf(14 to "超广角", 24 to "主摄", 70 to "长焦 1", 120 to "长焦 2"))
        compose.setContent { MaterialTheme { Column(Modifier.fillMaxSize().background(ink)) {
            LensBar(state, true, { selected = it })
            GalleryButton({ opened++ })
        } } }
        for (name in state.lensLabels.values) compose.onNodeWithContentDescription(name).assertIsDisplayed()
        compose.onNodeWithContentDescription("长焦 2").performClick()
        compose.onNodeWithTag("gallery-button").assertHasClickAction().performClick()
        compose.runOnIdle {
            assertEquals(120, selected); assertEquals(1, opened)
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                File("build/update-ui/album-four-lenses.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally { bitmap.recycle() }
        }
    }
}
