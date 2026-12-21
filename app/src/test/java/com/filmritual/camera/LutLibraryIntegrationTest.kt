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
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LutLibraryIntegrationTest {
    @Test fun flexibleImportDeleteReloadAndReimportNeverRemoveBuiltinsOrSource() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val source = File(context.cacheDir, "MyCurve.cube").apply {
            writeBytes("#LUMIXPHOTOSTYLE L.MONO\nLUT_1D_SIZE 2\n1 0 0\n0 1 1\n".toByteArray(Charsets.UTF_16))
        }
        val library = LutLibrary(context).apply { load() }
        assertFalse(library.delete("duo-gr3-negative"))
        assertEquals(1, library.importDocuments(listOf(Uri.fromFile(source)), RecordingMedium.FILM).added)
        val imported = library.presets().single { it.imported }
        assertFalse(imported.needsAdapter)
        assertEquals(listOf(191, 128, 191), library.cube(imported.film).sample(.25f, .5f, .75f))
        assertTrue(library.delete(imported.film.key))
        assertFalse(library.delete(imported.film.key))
        assertTrue(source.isFile)
        assertEquals(333, LutLibrary(context).load().size)
        assertFalse(File(context.filesDir, "lut-library/${imported.film.key}.clut").exists())
        assertEquals(1, library.importDocuments(listOf(Uri.fromFile(source)), RecordingMedium.FILM).added)
        assertEquals(listOf(191, 128, 191), library.cube(imported.film).sample(.25f, .5f, .75f))
    }
    private val identity = "LUT_3D_SIZE 2\n0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n"

    @Test fun legacyPhotoStyleIndexIsReassessedWithoutReimporting() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val directory = File(context.filesDir, "lut-library").apply { mkdirs() }
        val records = JSONArray()
        listOf("L.MONO", "V-Log", "Std_WDR").forEachIndexed { n, name ->
            val hash = (n + 1).toString().repeat(64)
            File(directory, "user-$hash.clut").outputStream().use { stream ->
                java.io.DataOutputStream(stream).use { out -> out.writeInt(2); out.write(Cube.parse(identity.reader()).rgb) }
            }
            records.put(JSONObject().apply {
                put("id", "user-$hash"); put("hash", hash); put("label", name); put("brand", "我的导入")
                put("medium", "SD"); put("input", "松下 $name 基底，需要输入适配"); put("needsAdapter", true)
            })
        }
        File(directory, "index.json").writeText(records.toString())
        val presets = LutLibrary(context).load().filter { it.imported }.associateBy { it.film.label }
        assertFalse(presets.getValue("L.MONO").needsAdapter)
        assertTrue(presets.getValue("V-Log").needsAdapter)
        assertTrue(presets.getValue("Std_WDR").needsAdapter)
    }

    @Test fun importSkipsBadFileAndSurvivesReloadAndDuplicateImport() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val bad = File(context.cacheDir, "invalid.cube").apply { writeText("LUT_3D_SIZE 2\n0 0 0\n") }
        val good = File(context.cacheDir, "Custom_Look.CUBE").apply { writeText(identity) }
        val library = LutLibrary(context)
        assertEquals(333, library.load().size)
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

    @Test fun fullBundleHasUniqueSourcesAndGuardsSpecializedInputs() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val library = LutLibrary(context)
        val presets = library.load()
        assertEquals(333, presets.size)
        assertEquals(333, presets.map { it.hash }.toSet().size)
        assertEquals(13, presets.count { it.film.key.startsWith("duo-") })
        assertEquals(RecordingMedium.entries.toSet(), presets.map { it.medium }.toSet())
        for (camera in DigitalCamera.entries) {
            assertTrue(camera.title, presets.any { it.medium == RecordingMedium.SD && camera in it.cameras && !it.needsAdapter })
            context.assets.open("duo/${camera.plate}").use { assertTrue(it.read() >= 0) }
        }
        val hiBw = presets.single { it.film.key == "duo-gr3-hibw" }
        assertTrue(hiBw.matchesCamera(DigitalCamera.GR2))
        assertTrue(hiBw.matchesCamera(DigitalCamera.GR3))
        assertFalse(hiBw.matchesCamera(DigitalCamera.G12))
        val manifest = context.assets.open("duo/looks.json").bufferedReader().use { JSONArray(it.readText()) }
        var sourceFiles = 0
        for (i in 0 until manifest.length()) {
            val metadata = manifest.getJSONObject(i)
            val preset = presets.single { it.film.key == metadata.getString("id") }
            sourceFiles += metadata.getJSONArray("sourcePaths").length()
            if (metadata.getString("category") == "技术转换" ||
                (preset.phoneAsset == null && Regex("V-Log", RegexOption.IGNORE_CASE).containsMatchIn(preset.input))) {
                assertTrue(preset.film.label, preset.needsAdapter)
            }
            if (preset.phoneAsset != null) {
                assertFalse(preset.needsAdapter)
                assertEquals(65, library.cube(preset.film).size)
                assertTrue(preset.appearsIn(RecordingMedium.SD))
            }
            assertTrue(preset.group.isNotBlank())
            assertFalse(preset.imported)
        }
        assertEquals(318, sourceFiles)
        assertEquals(10, presets.count { it.phoneAsset != null })
        assertEquals(15, presets.count { it.needsAdapter })
        for (camera in DigitalCamera.entries) {
            val selected = recommendedDigitalLook(presets, camera, null)!!
            assertEquals(1, presets.count { camera in it.defaultFor })
            assertTrue(camera.name, camera in selected.defaultFor)
            assertTrue(camera in selected.cameras)
            val custom = presets.first { it.medium == RecordingMedium.FILM && !it.needsAdapter }
            assertEquals(custom, recommendedDigitalLook(presets, camera, custom.film.key))
            val blocked = presets.first { it.needsAdapter }
            assertEquals(selected, recommendedDigitalLook(presets, camera, blocked.film.key))
        }
    }

    @Test fun previouslyImportedPolaroidRetainsFavoritesAndOrder() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val lib = LutLibrary(context)
        val warm = lib.load().single { it.film.key == "instant-open-690-warm" }
        val old = "user-${warm.hash}"
        val other = "user-" + "0".repeat(64)
        val prefs = context.getSharedPreferences("polaroid-upgrade", Context.MODE_PRIVATE)
        val order = LookArrangement(prefs)
        order.toggleStar(old)
        order.used(old)
        order.used(warm.film.key)
        order.choose(LookOrder.CUSTOM, listOf(old, other, warm.film.key))
        repeat(2) { order.adoptBundledLooks(lib::resolveKey) }
        val restored = LookArrangement(prefs)
        assertTrue(restored.starred(warm.film.key))
        assertFalse(restored.starred(old))
        assertEquals(2L, restored.state.uses.getValue(warm.film.key))
        assertEquals(listOf(warm.film.key, other), restored.state.order)
    }

    @Test fun upgradeResolvesPreviouslyImportedBundleAndPreservesDifferentMedium() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val initial = LutLibrary(context).apply { load() }
        val film = initial.presets().first { it.medium == RecordingMedium.FILM && !it.needsAdapter }
        val sd = initial.presets().first { it.medium == RecordingMedium.SD && !it.needsAdapter }
        val directory = File(context.filesDir, "lut-library")
        val index = JSONArray()
        for (preset in listOf(film, sd)) {
            val oldKey = "user-${preset.hash}"
            context.assets.open(checkNotNull(preset.asset)).use { source ->
                File(directory, "$oldKey.clut").outputStream().use { source.copyTo(it) }
            }
            index.put(JSONObject().apply {
                put("id", oldKey); put("hash", preset.hash); put("label", "Old import")
                put("brand", preset.film.brand); put("medium", RecordingMedium.FILM.name)
                put("input", preset.input); put("group", preset.group)
            })
        }
        File(directory, "index.json").writeText(index.toString())
        val upgraded = LutLibrary(context)
        val visible = upgraded.load()
        assertEquals(334, visible.size)
        assertEquals(film.film.key, upgraded.resolveKey("user-${film.hash}"))
        assertEquals("user-${sd.hash}", upgraded.resolveKey("user-${sd.hash}"))
        assertEquals(sd.film.key, upgraded.resolveKey(sd.film.key))
        assertNull(upgraded.resolveKey(null))
        assertEquals("custom-key", upgraded.resolveKey("custom-key"))
        assertFalse(visible.any { it.film.key == "user-${film.hash}" })
        assertEquals(RecordingMedium.FILM, visible.single { it.imported }.medium)
        assertTrue(File(directory, "user-${film.hash}.clut").isFile)
        val oldFilm = film.film.copy(key = "user-${film.hash}")
        assertEquals(initial.cube(film.film).sample(.4f, .5f, .6f), upgraded.cube(oldFilm).sample(.4f, .5f, .6f))
    }
}
