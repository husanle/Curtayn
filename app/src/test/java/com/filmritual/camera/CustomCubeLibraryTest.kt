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
    @Test fun flexibleImportDeletionAndReimportProtectOriginalFilesAndFixedLooks() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File(context.cacheDir, "Curve.cube").apply {
            writeBytes("LUT_1D_SIZE 2\n1 0 0\n0 1 1\n".toByteArray(Charsets.UTF_16))
        }
        val library = CustomCubeLibrary(context).apply { load() }
        assertFalse(library.delete(Film.EKTAR.key))
        assertEquals(1, library.importFiles(listOf(Uri.fromFile(source))).added.size)
        val film = library.presets().single().film
        assertEquals(listOf(191, 128, 191), library.cube(film).sample(.25f, .5f, .75f))
        assertTrue(library.delete(film.key))
        assertFalse(library.delete(film.key))
        assertTrue(source.isFile)
        assertTrue(CustomCubeLibrary(context).load().isEmpty())
        assertFalse(File(context.filesDir, "custom-cubes/${film.key}.clut").exists())
        assertEquals(1, library.importFiles(listOf(Uri.fromFile(source))).added.size)
        assertEquals(listOf(191, 128, 191), library.cube(film).sample(.25f, .5f, .75f))
    }
    @Test fun photoStyleHeaderSurvivesImportAndLegacyFlagsAreReassessed() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File(context.cacheDir, "Mono.CUBE").apply { writeText("#LUMIXPHOTOSTYLE L.MONO\n" + identityCube) }
        val library = CustomCubeLibrary(context).apply { load() }
        assertEquals(1, library.importFiles(listOf(Uri.fromFile(source))).added.size)
        val preset = library.presets().single()
        assertFalse(preset.input.needsAdapter)
        assertTrue(preset.input.description.contains("L.MONO"))
        val index = File(context.filesDir, "custom-cubes/index.json")
        val records = org.json.JSONArray(index.readText())
        assertTrue(records.getJSONObject(0).getString("inputHeader").contains("L.MONO"))
        records.getJSONObject(0).apply {
            remove("inputHeader"); put("needsAdapter", true); put("input", "松下 L 基底，需要输入适配")
        }
        index.writeText(records.toString())
        val upgraded = CustomCubeLibrary(context).apply { load() }
        assertFalse(upgraded.presets().single().input.needsAdapter)
        assertEquals(1, upgraded.importFiles(listOf(Uri.fromFile(source))).duplicates)
        val restored = CustomCubeLibrary(context).load().single()
        assertTrue(restored.inputHeader.contains("L.MONO"))
        assertTrue(restored.input.description.contains("L.MONO"))
        assertEquals(preset.film.key, restored.film.key)
    }

    @Test fun knownPhantomImportsUseVerifiedPhoneCacheAndKeepOriginalPrivateTable() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val adapters = context.assets.open("phone-input/index.json").bufferedReader().use { org.json.JSONObject(it.readText()) }
        assertEquals(10, adapters.length())
        val hash = adapters.keys().next()
        val directory = File(context.filesDir, "custom-cubes").apply { mkdirs() }
        val privateTable = File(directory, "cube-$hash.clut")
        privateTable.outputStream().use { stream -> java.io.DataOutputStream(stream).use { out ->
            out.writeInt(2); out.write(Cube.parse(identityCube.reader()).rgb)
        } }
        val original = privateTable.readBytes()
        File(directory, "index.json").writeText(org.json.JSONArray().put(org.json.JSONObject().apply {
            put("hash", hash); put("label", "Legacy Phantom"); put("input", "Log 基底，需要输入适配"); put("needsAdapter", true)
        }).toString())
        val library = CustomCubeLibrary(context)
        val preset = library.load().single()
        assertFalse(preset.input.needsAdapter)
        assertTrue(preset.input.description.contains("近似适配"))
        assertEquals(65, library.cube(preset.film).size)
        assertArrayEquals(original, privateTable.readBytes())
        adapters.keys().forEach { key ->
            val metadata = adapters.getJSONObject(key)
            val bytes = context.assets.open(metadata.getString("asset")).use { it.readBytes() }
            val sha = java.security.MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it.toInt() and 255) }
            assertEquals(metadata.getString("sha256"), sha)
            assertEquals(65, Cube.readPacked(bytes.inputStream()).size)
        }
    }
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

    @Test fun plainFilmKeepsItsLutAndFineGrainWhileCustomGrainCanBeZero() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = CustomCubeLibrary(context).apply { load() }
        val cube = library.cube(Film.EKTAR)
        assertTrue(cube.size in 2..65)
        assertEquals(0f, FilmRender(Film.EKTAR, 3200, grainAmount = 0f).grain.strength, 0f)
        val grain=FilmRender(Film.EKTAR,100).grain
        assertTrue(grain.strength>0f)
        assertTrue(grain.size<Grain.at(100,false).size)
        assertEquals("My CUBEs", translate("我的 CUBE", UiLanguage.EN))
    }
}
