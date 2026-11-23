package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

class FilmPresentationTest {
    private fun look(name: String, brand: String = "GLOAM") = Film.EKTAR.copy(key = "bundle-example", label = name, brand = brand)

    @Test fun cinemaStocksShareKodakShelfButKeepDifferentEmulsions() {
        val daylight = checkNotNull(identifyFilmStock(look("250D +1"), "250D / G-HALF"))
        val daylightAlias = checkNotNull(identifyFilmStock(look("ZHAOHE 5207")))
        val slow = checkNotNull(identifyFilmStock(look("50DH")))
        val tungsten = checkNotNull(identifyFilmStock(look("500TV2 -1")))
        assertEquals("Kodak", daylight.brand)
        assertEquals(daylight.key, daylightAlias.key)
        assertEquals(3, setOf(daylight.key, slow.key, tungsten.key).size)
        assertEquals(listOf(250, 50, 500), listOf(daylight.iso, slow.iso, tungsten.iso))
        assertEquals("duo/film-250d.png", daylight.artwork)
    }

    @Test fun authorPortraRecipesShareExistingStockWithoutReplacingOriginal() {
        val original = checkNotNull(identifyFilmStock(look("Portra 400", "Kodak")))
        val creator = checkNotNull(identifyFilmStock(look("PT400L SP V4", "柯达风格"), "Portra 400 / SP 日系"))
        assertEquals(original.key, creator.key)
        assertEquals("Kodak", canonicalFilmBrand("柯达风格"))
        assertEquals("Fujifilm", canonicalFilmBrand("富士风格（推断）"))
        assertEquals("Kodak", original.brand)
        assertNull(original.artwork) // Reuse the existing catalog image.
        assertNull(identifyFilmStock(look("M72")))
    }

    @Test fun lomoAndUnknownOlderStocksDoNotBecomeKodakCinemaCans() {
        assertEquals("Lomography", identifyFilmStock(look("LOMO92 V2 Plady"))?.brand)
        assertEquals("duo/film-lomo92.png", identifyFilmStock(look("LOMO92 V2 Plady"))?.artwork)
        assertEquals("Kodak", identifyFilmStock(look("5205E V3"))?.brand)
        assertEquals("Fujifilm", identifyFilmStock(look("8552E"))?.brand)
        assertNull(identifyFilmStock(look("5205E V3"))?.artwork)
        assertNull(identifyFilmStock(look("8552E"))?.artwork)
        assertEquals("待确认品牌", canonicalFilmBrand("GLOAM"))
        assertEquals("Fujifilm", identifyFilmStock(look("XT400 cold"))?.brand)
        assertEquals("fuji-fujicolor-100-box", identifyFilmStock(look("C100 +1"), "C100 / U2")?.key)
    }

    @Test fun digitalRoutingRecognizesEachAdditionalBody() {
        for ((name, camera) in mapOf(
            "Ricoh_GR2_POSI" to DigitalCamera.GR2, "GR II" to DigitalCamera.GR2,
            "Ricoh_GR4_CinemaYellow" to DigitalCamera.GR4, "GRD CLASSIC" to DigitalCamera.GRD,
            "G12 NATURAL" to DigitalCamera.G12, "M240 Smooth" to DigitalCamera.M240,
            "EPSON_RD1_STD_sRGB" to DigitalCamera.RD1, "CONTAX N DIGITAL Hard" to DigitalCamera.CONTAX_N,
            "Hasselblad_HNCS" to DigitalCamera.HASSELBLAD,
        )) assertEquals(name, camera, cameraFor(name))
    }
}
