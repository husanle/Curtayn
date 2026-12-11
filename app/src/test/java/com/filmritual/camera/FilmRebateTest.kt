package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test
import java.io.File

class FilmRebateTest {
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
