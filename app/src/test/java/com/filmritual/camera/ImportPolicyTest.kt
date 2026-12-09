package com.filmritual.camera

import android.net.Uri
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ImportPolicyTest {
    private val photos = (1..13).map { Uri.parse("content://media/external/images/media/$it") }

    @Test fun batchLimitsCancellationAndPerItemErrors() = runBlocking {
        suspend fun run(n: Int, stopAfter: Int = 12): BatchResult {
            var progress = 0
            return processBatch(photos.take(n), { progress == stopAfter }, { progress = it }) { i, uri ->
                if (i == 2) error("bad image")
                SavedFrame(uri, 80, 60)
            }
        }
        assertEquals(1, run(1).saved.size)
        val result = run(12)
        assertEquals(11, result.saved.size)
        assertEquals(listOf(3), result.failed)
        assertFalse(result.stopped)
        val stopped = run(12, 2)
        assertEquals(2, stopped.saved.size)
        assertTrue(stopped.stopped)
        for (n in listOf(0, 13)) assertTrue(runCatching { run(n) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test fun railDoesNotDependOnSourceFormatAndMemoryIsBounded() {
        val cube = Film.EKTAR.copy(key = "cube-fixture", format = "自定义 LUT")
        assertEquals(ImportShelf.CUBE, cube.importShelf)
        assertEquals(ImportShelf.FILM, Film.EKTAR.importShelf)
        assertEquals(ImportShelf.INSTANT, Film.EKTAR.copy(type = "彩色即显片").importShelf)
        assertNotNull(ImportStyle(FilmRender(cube, 100), true).edge(0))
        assertNull(ImportStyle(FilmRender(cube, 100), false).edge(0))
        assertEquals(1024, outputBandRows(4000, 3000))
        for (width in listOf(4032, 8192, 16000, 20000, 65000))
            assertTrue(outputBandRows(width, 12000) * width * 4 <= 16 * 1024 * 1024)
    }
}
