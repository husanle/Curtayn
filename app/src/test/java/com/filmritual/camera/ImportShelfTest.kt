package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class ImportShelfTest {
    @Test fun categoriesUseStoredMediumAndRespectCatalogAndPrivateImports() {
        val roll = ImportLook(Film.EKTAR, null)
        val pack = ImportLook(Film.EKTAR.copy(type = "彩色即显片"), null)
        val imported = ImportLook(Film.EKTAR, LutPreset(Film.EKTAR, RecordingMedium.SD,
            DigitalCamera.M9, "sRGB", false, true, "Custom"))
        assertTrue(roll.matches(ImportShelf.FILM, "ektar"))
        assertTrue(pack.matches(ImportShelf.INSTANT, ""))
        assertFalse(pack.matches(ImportShelf.FILM, ""))
        assertTrue(imported.matches(ImportShelf.DIGITAL, "leica m9"))
        assertTrue(imported.matches(ImportShelf.IMPORTED, "Custom"))
        assertFalse(imported.matches(ImportShelf.FILM, "Kodak"))
        assertEquals(listOf(roll,pack,imported), listOf(roll,pack,imported).filter { it.matches(ImportShelf.ALL, "  Kodak ") })
    }
}
