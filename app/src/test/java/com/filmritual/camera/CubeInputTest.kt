package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class CubeInputTest {
    @Test fun sdrPhotoStylesKeepCompleteTagsAndCanBeTried() {
        for (tag in listOf("STD", "L.MONO", "L.MONO.S", "PORT", "CNED2", "VIVID", "NAT")) {
            val basis = InputBasis.inspect("Custom.cube", "#LUMIXPHOTOSTYLE $tag\n")
            assertFalse(tag, basis.needsAdapter)
            if (tag != "STD") assertTrue(basis.description.contains(tag))
        }
        assertTrue(InputBasis.inspect("Custom.cube", "#LUMIXPHOTOSTYLE VLOG").needsAdapter)
        assertTrue(InputBasis.inspect("Custom.cube", "#INPUTGAMMA: LogC3").needsAdapter)
        assertTrue(InputBasis.inspect("Custom.cube", "#INPUTGAMMA HLG").needsAdapter)
        assertFalse(InputBasis.inspect("Custom.cube", "#INPUTCOLORSPACE sRGB").needsAdapter)
    }
    @Test fun oldSdrFlagsMigrateButTrueLogDoesNot() {
        assertFalse(InputBasis.reassessStored("松下 L 基底，需要输入适配", true).needsAdapter)
        assertFalse(InputBasis.reassessStored("松下 Cinelike D2 基底，需要输入适配", true).needsAdapter)
        assertTrue(InputBasis.reassessStored("松下 V-Log 基底，需要输入适配", true).needsAdapter)
        assertTrue(InputBasis.reassessStored("声明了 Log 或专用输入基底，需要适配", true).needsAdapter)
    }
    @Test fun genericFilmColorIsStableAndVaried() {
        assertEquals(defaultFilmColor("custom"), defaultFilmColor("custom"))
        assertTrue((0..20).map { defaultFilmColor("film-$it") }.toSet().size >= 6)
    }
}
