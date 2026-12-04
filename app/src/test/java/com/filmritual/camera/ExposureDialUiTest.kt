package com.filmritual.camera

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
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
@Config(sdk = [35], qualifiers = "zh-rCN-w360dp-h560dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class ExposureDialUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    @Test fun engravedBrandDialsExposeSignedRangeAndChangeByDetents() {
        val range = ExposureDialRange(-9, 9, 1f / 3)
        val value = mutableFloatStateOf(0f)
        compose.setContent { MaterialTheme { Column(Modifier.fillMaxSize().background(ink)) {
            for (design in listOf(ExposureDialDesign.X100VI, ExposureDialDesign.EOS5D2, ExposureDialDesign.SX70)) {
                FilmText(design.name, color = paper)
                ExposureDial(value.floatValue, range, design, true, { value.floatValue = range.quantize(it) }, Modifier.size(100.dp))
            }
        } } }
        compose.onAllNodesWithTag("exposure-dial")[0].performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        compose.runOnIdle { assertEquals(1f, value.floatValue, .0001f) }
        compose.onAllNodesWithTag("exposure-dial")[0].performSemanticsAction(SemanticsActions.SetProgress) { it(8f) }
        compose.runOnIdle { assertEquals(3f, value.floatValue, .0001f); value.floatValue = 0f }
        compose.runOnIdle {
            val view = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
            try {
                view.draw(Canvas(bitmap))
                File("build/exposure-ui/engraved-dials.png").apply { parentFile?.mkdirs() }.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            } finally { bitmap.recycle() }
        }
        compose.onAllNodesWithTag("exposure-dial")[0].performTouchInput { swipe(center, center + androidx.compose.ui.geometry.Offset(width * .18f, 0f), 400) }
        compose.runOnIdle { assertTrue(value.floatValue < 0f); assertEquals(0f, value.floatValue * 3 - kotlin.math.round(value.floatValue * 3), .001f) }
    }
}
