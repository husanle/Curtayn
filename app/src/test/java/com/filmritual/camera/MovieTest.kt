package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class MovieTest {
    @Test fun resizeWithoutStretchingOrUpscaling() {
        assertEquals(ClipSize(1920,1080), fitMovie(3840,2160))
        assertEquals(ClipSize(1080,1920), fitMovie(2160,3840))
        assertEquals(ClipSize(1080,1080), fitMovie(2048,2048))
        assertEquals(ClipSize(640,478), fitMovie(641,479))
        assertEquals(ClipSize(320,240), fitMovie(320,240))
        assertEquals(ClipSize(960,720), fitMovie(1920,1440,1280,720,16,16))
        assertTrue(runCatching { fitMovie(0,800) }.isFailure)
    }
    @Test fun portraitCanUseLandscapeEncoderBeforeFallingBack() {
        val target = movieTarget(720, 1280, 2, 2) { w, h -> w <= 1280 && h <= 720 }
        assertEquals(MovieTarget(ClipSize(1280,720), true), target)
        assertEquals(MovieTarget(ClipSize(1080,1920), false),
            movieTarget(2160,3840,2,2) { _, _ -> true })
    }
    @Test fun elapsedTime() {
        assertEquals("00:00", movieTime(-1))
        assertEquals("01:02", movieTime(62999))
        assertEquals("60:02", movieTime(3602000))
    }
}
