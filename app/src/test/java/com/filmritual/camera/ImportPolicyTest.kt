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
        for (format in listOf("135", "120", "CUBE", "")) {
            val film = Film.EKTAR.copy(format = format)
            assertNotNull(filmEdgeFor(RecordingMedium.FILM, true, film, 1))
            assertNull(filmEdgeFor(RecordingMedium.FILM, false, film, 1))
            assertNull(filmEdgeFor(RecordingMedium.INSTANT, true, film, 1))
            assertNull(filmEdgeFor(RecordingMedium.SD, true, film, 1))
        }
        assertEquals(1024, outputBandRows(4000, 3000))
        for (width in listOf(4032, 8192, 16000, 20000, 65000))
            assertTrue(outputBandRows(width, 12000) * width * 4 <= 16 * 1024 * 1024)
    }
}
