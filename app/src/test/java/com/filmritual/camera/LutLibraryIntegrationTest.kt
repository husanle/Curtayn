package com.filmritual.camera

import android.content.Context
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LutLibraryIntegrationTest {
    private val identity = "LUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n"

    @Test fun importSkipsBadFileAndSurvivesReloadAndDuplicateImport() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bad = File(context.cacheDir, "invalid.cube").apply { writeText("LUT_3D_SIZE 2\n0 0 0\n") }
        val good = File(context.cacheDir, "Custom_Look.CUBE").apply { writeText(identity) }
        val library = LutLibrary(context)
        assertEquals(13, library.load().size)
        val report = library.importDocuments(listOf(Uri.fromFile(bad), Uri.fromFile(good)), RecordingMedium.SD)
        assertEquals(1, report.added)
        assertEquals(1, report.errors.size)
        val imported = library.presets().single { it.imported }
        assertEquals(RecordingMedium.SD, imported.medium)
        assertEquals(listOf(255, 0, 128), library.cube(imported.film).sample(1f, 0f, .5f))
        val duplicate = library.importDocuments(listOf(Uri.fromFile(good)), RecordingMedium.SD)
        assertEquals(0, duplicate.added)
        assertEquals(1, duplicate.duplicate)
        val restarted = LutLibrary(context)
        val restored = restarted.load().single { it.imported }
        assertEquals(imported.film.key, restored.film.key)
        assertEquals(listOf(255, 0, 128), restarted.cube(restored.film).sample(1f, 0f, .5f))
    }

    @Test fun declaredLogInputIsStoredButBlockedFromUse() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File(context.cacheDir, "look.cube").apply { writeText("#INPUTGAMMA:N-Log\n" + identity) }
        val library = LutLibrary(context)
        library.load()
        assertEquals(1, library.importDocuments(listOf(Uri.fromFile(source)), RecordingMedium.SD).added)
        assertTrue(library.presets().single { it.imported }.needsAdapter)
    }
}
