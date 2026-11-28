package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class LensZoomTest {
    @Test fun compatibilityModeNeverInventsZoomPresets() {
        val choices = compatibleFocals(24.0, .6f, 4.3f, setOf(14, 24, 75, 100, 200))
        assertEquals(setOf(14, 24, 75, 100), choices)
        assertFalse(choices.any { it in setOf(48, 72, 103, 120, 200) })
    }

    @Test fun fixedZoomDoesNotInventAnUnavailableLens() {
        assertEquals(setOf(23), compatibleFocals(23.2, 1f, 1f, setOf(14, 23, 75)))
        assertTrue(compatibleFocals(Double.NaN, .6f, 10f, setOf(24)).isEmpty())
        assertTrue(compatibleFocals(24.0, 0f, 10f, setOf(24)).isEmpty())
    }

    @Test fun labelsKeepRealModulesOutsideTheCompatibilityZoomRange() {
        val native = setOf(14, 24, 75, 200)
        val labels = nativeLensLabels(native, 24)
        assertEquals(native, labels.keys)
        assertEquals("超广角", labels[14])
        assertEquals("主摄", labels[24])
        assertEquals("长焦 1", labels[75])
        assertEquals("长焦 2", labels[200])
        assertFalse(compatibleFocals(24.0, 1f, 4f, native).contains(14))
        assertEquals(mapOf(21 to "自拍"), nativeLensLabels(setOf(21), 21, true))
        assertTrue(nativeLensLabels(emptySet(), null).isEmpty())
    }
}
