package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FilmRebateTest {
    @Test fun automaticStyleResolvesAliasesAndManualStyleOnlyChangesAppearance() {
        val catalog = File("src/main/assets/films/catalog.tsv").reader().use(Film::readCatalog).associateBy(Film::key)
        for ((key, style) in mapOf("fuji-c200" to EdgeStyle.FUJI, "delta-100" to EdgeStyle.MONO,
            "ektar-100" to EdgeStyle.KODAK, "fuji-provia-100f" to EdgeStyle.SLIDE,
            "kodak-5207-open" to EdgeStyle.CINEMA, "kodak-5219-open" to EdgeStyle.CINEMA)) {
            val stock = catalog.getValue(key)
            val auto = FilmEdge(stock, 8)
            assertEquals(key, style, auto.style)
            for (option in EdgeStyle.entries.drop(1)) {
                val manual = ImportStyle(FilmRender(stock, stock.iso, edgeStyle = option), true).edge(7)!!
                assertEquals(option, manual.style)
                assertEquals(auto.stock, manual.stock)
                assertEquals("08", manual.frameLine)
            }
        }
        fun code(label: String) = FilmEdge(Film.EKTAR.copy(key = "cube-import", label = label), 1).codeLine
        assertEquals("EN 5207", code("5207 +2"))
        assertEquals("EJ 5219", code("Kodak Vision3 500T warm"))
        assertEquals("PRO 400L", code("PR400L 冷调"))
        assertEquals("400TX", code("TX400 +1"))
        assertEquals("DELTA 100", code("Ilford Delta 100"))
        assertEquals("5056", code("52071"))
        val grouped = Film.EKTAR.copy(key = "user-import", label = "冷调", stockKey = "vision2-250d")
        assertEquals("EQ 5205", FilmEdge(grouped, 1).codeLine)
        assertEquals("vision2-250d", identifyFilmStock(grouped, "5205 250D")?.key)
    }

    @Test fun defaultFollowsMediumAndExplicitSelectionSurvivesLookChanges() {
        assertEquals(FrameType.NONE, automaticFrame(false, false, false))
        assertEquals(FrameType.FILM, automaticFrame(true, false, false))
        assertEquals(FrameType.INSTANT, automaticFrame(true, true, false))
        assertEquals(FrameType.NONE, automaticFrame(true, false, true))
        val digital = FilmRender(Film.EKTAR, 100).movieBorder(null, FrameType.NONE)
        assertFalse(digital.hasMovieBorder)
        val shot = digital.movieBorder(FrameType.FILM, FrameType.NONE)
        val changed = shot.copy(film = Film.DELTA100).movieBorder(shot.manualFrame, FrameType.INSTANT)
        assertEquals(FrameType.FILM, changed.movieFrame)
        assertEquals(FrameType.INSTANT, changed.movieBorder(null, FrameType.INSTANT).movieFrame)
        assertNotEquals(shot.plateKey(1f), shot.copy(edgeStyle = EdgeStyle.MONO).plateKey(1f))
        assertNotEquals(shot.plateKey(1f), shot.plateKey(.75f))
        assertNotEquals(shot.plateKey(1f), changed.plateKey(1f))
        assertEquals(shot.plateKey(1f), shot.copy(strength = .36f).plateKey(1f))
    }

    @Test fun videoHolesMaintainProportionsAndRotateWithTheStrip() {
        for (height in listOf(1280, 960, 720, 600)) {
            val strip = FilmStripLayout(1280, height, movie = true)
            assertEquals(strip.count, FilmStripLayout(height, 1280, movie = true).count)
            assertEquals(4.75f, strip.pitch / strip.mm, .26f)
            assertEquals(strip.stripLength.toFloat(), strip.holeCenter(strip.count - 1) + strip.holeCenter(0), .01f)
        }
    }

    @Test fun noUserTitleCanLeakIntoTheMargins() {
        val unknown = Film.EKTAR.copy(key = "cube-my-look", label = "我的照片 A-102", brand = "自定义")
        assertEquals("KODAK PORTRA 400", FilmEdge(unknown, 1).stockLine)
        assertEquals("5056", FilmEdge(unknown, 1).codeLine)
        assertEquals("EN 5207", FilmEdge(unknown.copy(label = "5207 暖调"), 2).codeLine)
        assertEquals("EJ 5219", FilmEdge(unknown.copy(label = "5219 cold +2"), 3).codeLine)
        val catalog = File("src/main/assets/films/catalog.tsv").reader().use(Film::readCatalog)
        catalog.forEach { film ->
            val edge = FilmEdge(film, 1)
            assertTrue(edge.stockLine.all { it.code in 32..126 })
            assertTrue(edge.codeLine.all { it.code in 32..126 })
            if (film.type.contains("负片") || film.type.contains("反转")) assertNotNull(film.key, film.rebate())
        }
    }
}
