package com.filmritual.camera

import android.graphics.ImageFormat
import android.util.Size
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
class CaptureCapabilitiesTest {
    @Test fun highestPixelModeWinsOverOrdinaryBinnedJpeg() {
        val caps=CaptureCapabilities(listOf(Size(4096,3072)),listOf(Size(8192,6144)))
        assertEquals(CaptureTarget(Size(8192,6144),CapturePixelMode.MAXIMUM),caps.target)
    }
    @Test fun fullResolutionYuvIsUsedWhenJpegIsOnlyBinned() {
        val caps=CaptureCapabilities(listOf(Size(4000,3000)),emptyList(),listOf(Size(16000,12000)))
        assertEquals(ImageFormat.YUV_420_888,caps.target!!.format)
        assertEquals(Size(16000,12000),caps.target!!.size)
    }
    @Test fun jpegWinsAtEqualResolutionAndNoSizesMeansUnsupported() {
        assertEquals(ImageFormat.JPEG,CaptureCapabilities(listOf(Size(8000,6000)),listOf(Size(8000,6000)),listOf(Size(8000,6000))).target!!.format)
        assertNull(CaptureCapabilities(emptyList(),emptyList()).target)
    }
}
