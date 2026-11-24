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

internal const val identityCube = "LUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n"

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CustomCubeLibraryTest {
    @Test fun importValidatesEachFileAndWorksAfterSourceMovesAndLibraryReloads() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File(context.cacheDir, "Personal.CUBE").apply { writeText(identityCube) }
        val broken = File(context.cacheDir, "bad.cube").apply { writeText("LUT_3D_SIZE 2\n0 0 0\n") }
        val ignored = File(context.cacheDir, "note.txt").apply { writeText("not a LUT") }
        val library = CustomCubeLibrary(context)
        assertTrue(library.load().isEmpty())
        val report = library.importFiles(listOf(Uri.fromFile(broken), Uri.fromFile(source), Uri.fromFile(ignored)))
        assertEquals(report.toString(), 1, report.added.size)
        assertEquals(1, report.errors.size)
        assertEquals(1, report.ignored)
        val preset = library.presets().single()
        assertTrue(preset.film.isCustomCube)
        assertEquals("自定义 CUBE", preset.film.badge)
        assertFalse(preset.film.hasPerforations)
        assertEquals(listOf(255, 0, 128), library.cube(preset.film).sample(1f, 0f, .5f))
        val duplicate = library.importFiles(listOf(Uri.fromFile(source)))
        assertTrue(duplicate.added.isEmpty())
        assertEquals(1, duplicate.duplicates)
        assertTrue(source.delete())
        val restarted = CustomCubeLibrary(context)
        val restored = restarted.load().single()
        assertEquals(preset.film.key, restored.film.key)
        assertEquals(listOf(255, 0, 128), restarted.cube(restored.film).sample(1f, 0f, .5f))
    }

    @Test fun declaredInputProfilesArePreservedAndOrdinaryCubesStayUsable() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val log = File(context.cacheDir, "special.cube").apply { writeText("#INPUTGAMMA:N-Log\n" + identityCube) }
        val srgb = File(context.cacheDir, "standard.cube").apply { writeText("#INPUTGAMMA sRGB\n" + identityCube) }
        val library = CustomCubeLibrary(context).apply { load() }
        val report = library.importFiles(listOf(Uri.fromFile(log), Uri.fromFile(srgb)))
        assertEquals(report.toString(), 2, report.added.size)
        assertTrue(library.presets().single { it.film.label == "special" }.input.needsAdapter)
        assertFalse(library.presets().single { it.film.label == "standard" }.input.needsAdapter)
        val copy = CustomCubeLibrary(context).apply { load() }
        assertTrue(copy.presets().single { it.film.label == "special" }.input.needsAdapter)
    }

    @Test fun oversizedFileStopsBatchAndKeepsCompletedImports() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val good = File(context.cacheDir, "good.cube").apply { writeText(identityCube) }
        val huge = File(context.cacheDir, "huge.cube").apply {
            outputStream().use { stream ->
                val buffer = ByteArray(1024 * 1024)
                repeat(24) { stream.write(buffer) }
                stream.write(0)
            }
        }
        val later = File(context.cacheDir, "later.cube").apply { writeText("# different\n" + identityCube) }
        val library = CustomCubeLibrary(context).apply { load() }
        val report = library.importFiles(listOf(Uri.fromFile(good), Uri.fromFile(huge), Uri.fromFile(later)))
        assertEquals(report.toString(), 1, report.added.size)
        assertTrue(report.errors.single().contains("24 MiB"))
        assertEquals("good", CustomCubeLibrary(context).load().single().film.label)
    }

    @Test fun plainFilmStillUsesOriginalCurvesAndCustomGrainCanBeZero() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = CustomCubeLibrary(context).apply { load() }
        val cube = library.cube(Film.EKTAR)
        assertTrue(cube.size in 2..65)
        assertEquals(0f, FilmRender(Film.EKTAR, 3200, grainAmount = 0f).grain.strength, 0f)
        assertEquals(Grain.at(100, false), FilmRender(Film.EKTAR, 100).grain)
        assertEquals("My CUBEs", translate("我的 CUBE", UiLanguage.EN))
    }
}
