package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class RecordingMediumTest {
    @Test fun filmRequiresAdvanceButOtherMediaCanRepeat() {
        assertFalse(canExpose(RecordingMedium.FILM, Phase.NEEDS_WIND, false, true))
        assertTrue(canExpose(RecordingMedium.FILM, Phase.ARMED, false, true))
        for (medium in listOf(RecordingMedium.INSTANT, RecordingMedium.SD)) {
            assertTrue(canExpose(medium, Phase.NEEDS_WIND, false, true))
            assertTrue(canExpose(medium, Phase.ARMED, false, true))
            assertFalse(canExpose(medium, Phase.NEEDS_WIND, true, true))
            assertFalse(canExpose(medium, Phase.NEEDS_WIND, false, false))
        }
    }
    @Test fun importsUseContentCategoryBeforeAmbiguousFilmNames() {
        assertEquals(RecordingMedium.SD, mediumFor("机内色彩", "Kodak-like camera style", RecordingMedium.FILM))
        assertEquals(RecordingMedium.INSTANT, mediumFor("", "Instax v1", RecordingMedium.SD))
        assertEquals(RecordingMedium.FILM, mediumFor("", "Portra400SP V4", RecordingMedium.SD))
        assertEquals(RecordingMedium.FILM, mediumFor("", "My own look", RecordingMedium.FILM))
        assertEquals(RecordingMedium.SD, mediumFor("数码机身", "Ricoh GR3"))
        assertEquals(RecordingMedium.SD, mediumFor("", "Portrait daylight", RecordingMedium.SD))
    }
    @Test fun specializedInputsAreNotSilentlyTreatedAsStandard() {
        assertFalse(InputBasis.inspect("look.cube", "#LUMIXPHOTOSTYLE CNED2").needsAdapter)
        assertFalse(InputBasis.inspect("look.cube", "#LUMIXPHOTOSTYLE PORT").needsAdapter)
        assertTrue(InputBasis.inspect("vlog_ETERNA.cube", "").needsAdapter)
        assertFalse(InputBasis.inspect("Canon Portrait.cube", "#LUMIXPHOTOSTYLE STD").needsAdapter)
        assertFalse(InputBasis.inspect("look.cube", "#INPUTGAMMA sRGB").needsAdapter)
        for (gamma in listOf("V-Log", "S-Log3", "F-Log2", "CanonLog3", "N-Log", "D-Log", "Linear", "HLG")) {
            assertTrue(gamma, InputBasis.inspect("look.cube", "#INPUTGAMMA $gamma").needsAdapter)
            assertTrue(gamma, InputBasis.inspect("look.cube", "#INPUTGAMMA:$gamma").needsAdapter)
        }
        assertFalse(InputBasis.inspect("look.cube", "# Rec709 (800%)/sRGB -> FLog2 color look").needsAdapter)
    }
    @Test fun digitalGrainIsIndependentOfFilmIso() {
        val clean = FilmRender(Film.EKTAR, 3200, grainAmount = 0f)
        assertEquals(0f, clean.grain.strength, 0f)
        assertEquals(0f, FilmRender(Film.EKTAR, 100, strength = 0f).strength, 0f)
        assertFalse(clean.instantFrame)
        assertTrue(FilmRender(Film.EKTAR, 100, instantFrame = true).instantFrame)
    }

    @Test fun instantPaperCropsToActualFilmAndKeepsItsBorder() {
        for ((w, h) in listOf(8192 to 6144, 3024 to 4032)) for (format in InstantFormat.entries) for (rotation in listOf(0,90,180,270)) {
            val layout = InstantPrintLayout(w, h, format, rotation)
            assertTrue(layout.photoWidth <= w && layout.photoHeight <= h)
            assertTrue(layout.cropLeft >= 0 && layout.cropTop >= 0)
            val expected = if (rotation % 180 == 0) format.imageAspect else 1 / format.imageAspect
            assertEquals(expected, layout.photoWidth.toFloat()/layout.photoHeight, .001f)
            assertTrue(layout.photoLeft + layout.photoWidth <= layout.width)
            assertTrue(layout.photoTop + layout.photoHeight <= layout.height)
        }
    }
}
