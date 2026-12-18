package com.filmritual.camera

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.hypot

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class InstantControlRendererTest {
    @Test fun turningAllFiveDialsNeverMovesThePanelOrExposesRectangularEdges() {
        val assets = ApplicationProvider.getApplicationContext<Context>().assets
        val folder = File("build/instant-dial").apply { mkdirs() }
        for (model in InstantCamera.entries) {
            val source = assets.open(model.controlsArtwork).use { BitmapFactory.decodeStream(it) }!!
            val renderer = InstantControlRenderer(source)
            val width = 1056; val height = 352
            fun render(angle: Float) = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
                renderer.draw(Canvas(this), width.toFloat(), height.toFloat(), model.controls, angle, 1f)
            }
            val still = render(0f)
            val original = IntArray(width * height)
            still.getPixels(original, 0, width, 0, 0, width, height)
            val dial = model.controls.dialFace
            val x = width * dial.x; val y = height * dial.y
            // Surrounding metal, leather, mode button and release must remain bit-exact.
            val visibleDisc = minOf(height * dial.diameter / 2, x, width - x, y, height - y)
            for (angle in 24..336 step 24) {
                val turned = render(angle.toFloat())
                val pixels = IntArray(width * height)
                turned.getPixels(pixels, 0, width, 0, 0, width, height)
                var changed = 0
                var changedMetal = 0
                for (i in pixels.indices) if (pixels[i] != original[i]) {
                    changed++
                    // Catch clipped crescents even if a future crop changes the location of the rim.
                    if (android.graphics.Color.red(original[i]) > 120 || android.graphics.Color.red(pixels[i]) > 120)
                        changedMetal++
                    assertTrue("Panel moved: ${model.name} at $angle degrees", hypot(i % width + .5f - x, i / width + .5f - y) <= visibleDisc + 1f)
                }
                assertTrue("Wheel must still rotate: ${model.name}", changed > 100)
                if (model == InstantCamera.MINI90 || model == InstantCamera.SQ6 || model == InstantCamera.WIDE300)
                    assertEquals("Instax trim moved: ${model.name} at $angle degrees", 0, changedMetal)
                if (angle == 48) File(folder, "${model.asset}-turned.png").outputStream().use { turned.compress(Bitmap.CompressFormat.PNG, 100, it) }
                turned.recycle()
            }
            still.recycle(); source.recycle()
        }
    }
}
