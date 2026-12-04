package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class ExposureBiasTest {
    @Test fun thirdStopRangeIncludesBothEndpointsDespiteFloatRounding() {
        val range = ExposureDialRange(-9, 9, 1f / 3)
        assertEquals(-3f, range.minimum, .0001f); assertEquals(3f, range.maximum, .0001f)
        assertEquals(-3f, range.quantize(-8f), .0001f); assertEquals(3f, range.quantize(8f), .0001f)
    }
    @Test fun finerAndCoarserHardwareStepsStayOnSupportedIndices() {
        val fine = ExposureDialRange(-24, 24, 1f / 6)
        assertEquals(1f / 3, fine.quantize(.35f), .0001f)
        val coarse = ExposureDialRange(-4, 4, .5f)
        assertEquals(2f, coarse.maximum, .0001f); assertEquals(.5f, coarse.quantize(.36f), .0001f)
        assertFalse(ExposureDialRange(-9, 9, Float.NaN).supported)
        assertEquals(0f, ExposureDialRange().quantize(1f), .0001f)
    }
    @Test fun biasAddsToTheMeterReadingAndClampsOnlyAtHardwareLimits() {
        assertEquals(6, biasedExposureIndex(1f, 1f, 1f / 3, -9, 9))
        assertEquals(0, biasedExposureIndex(1f, -1f, 1f / 3, -9, 9))
        assertEquals(-3, biasedExposureIndex(0f, -1f, 1f / 3, -9, 9))
        assertEquals(9, biasedExposureIndex(2f, 3f, 1f / 3, -9, 9))
        assertEquals(-6, biasedExposureIndex(-1f, -3f, 1f / 3, -6, 6))
        assertEquals(0f, normalizedExposureBias(Float.NaN), .0001f)
    }
}
