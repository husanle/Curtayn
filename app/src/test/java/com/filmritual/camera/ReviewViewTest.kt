package com.filmritual.camera

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.IntSize
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class ReviewViewTest {
    @Test fun fullSensorZoomOnlyDecodesTheVisiblePixels() {
        val whole = ReviewView(IntSize(16000,12000), IntSize(1080,2000), 1f, Offset.Zero)
        val overview = whole.region()
        assertTrue(overview.sample > 1)
        assertTrue(overview.source.width().toLong() * overview.source.height() / overview.sample / overview.sample <= 5000000)
        val zoomed = whole.adjust(whole.center, Offset.Zero, 1f / whole.fit)
        val detail = zoomed.region()
        assertEquals(1, detail.sample)
        assertTrue(detail.source.width() in 1079..1082)
        assertTrue(detail.source.height() in 1999..2002)
        val corner = zoomed.adjust(whole.center, Offset(50000f,-50000f),1f).region()
        assertEquals(0, corner.source.left)
        assertEquals(12000, corner.source.bottom)
        assertEquals(overview, zoomed.adjust(whole.center,Offset.Zero,.01f).region())
    }
    @Test fun presetCropKeepsAllNativePixelsInTheSelectedArea() {
        assertEquals(NativeWindow(0,0,8192,6144), nativeWindow(8192,6144,1.0))
        assertEquals(3932, nativeWindow(8192,6144,24.0 / 50).width)
    }
}
