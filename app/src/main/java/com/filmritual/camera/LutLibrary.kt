package com.filmritual.camera

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.CancellationException
import org.json.JSONArray
import org.json.JSONObject
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import java.util.concurrent.ConcurrentHashMap
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.nio.file.AtomicMoveNotSupportedException

data class LutPreset(val film: Film, val medium: RecordingMedium, val camera: DigitalCamera?,
    val input: String, val needsAdapter: Boolean, val imported: Boolean, val group: String,
    val asset: String? = null, val hash: String = "", val curator: String = "", val variant: String = "",
    val cameras: Set<DigitalCamera> = camera?.let(::setOf) ?: emptySet()) {
    fun matchesCamera(model: DigitalCamera) = cameras.isEmpty() || model in cameras
}

data class ImportReport(val added: Int, val duplicate: Int, val errors: List<String>, val ignored: Int)

/** CUBE files are validated and compiled on import; rendering opens only a small binary cache. */
class LutLibrary(private val context: Context) {
    private val directory = File(context.filesDir, "lut-library").apply { mkdirs() }
    private val index = File(directory, "index.json")
    private val cache = linkedMapOf<String, Cube>()
    private val imported = ConcurrentHashMap<String, LutPreset>()
    private var builtins: List<LutPreset> = emptyList()
    private val known by lazy {
        context.assets.open("duo/recognized-luts.json").bufferedReader().use { JSONObject(it.readText()) }
    }

    fun load(): List<LutPreset> {
        val array = context.assets.open("duo/looks.json").bufferedReader().use { JSONArray(it.readText()) }
        builtins = (0 until array.length()).map { fromJson(array.getJSONObject(it), false) }
        if (index.isFile) runCatching { JSONArray(index.readText()) }.getOrNull()?.let { records ->
            for (i in 0 until records.length()) runCatching { fromJson(records.getJSONObject(i), true) }.getOrNull()?.let {
                if (File(directory, it.film.key + ".clut").isFile) imported[it.film.key] = it
            }
        }
        return presets()
    }

    fun presets(): List<LutPreset> = builtins + imported.values
        .filter { resolveKey(it.film.key) == it.film.key }.sortedBy { it.film.label }

    /** An import from Duo.1 may now be bundled. Keep its selection without a duplicate card.
     * Imports placed in a different medium keep their original route and private data. */
    fun resolveKey(key: String?): String? {
        if (key == null) return null
        val previous = imported[key]
        val hash = previous?.hash ?: key.takeIf { it.matches(Regex("user-[0-9a-f]{64}")) }
            ?.removePrefix("user-") ?: return key
        return builtins.firstOrNull { it.hash == hash && (previous == null || it.medium == previous.medium) }
            ?.film?.key ?: key
    }

    @Synchronized fun cube(film: Film): Cube {
        cache.remove(film.key)?.let { cache[film.key] = it; return it }
        val preset = (builtins + imported.values).firstOrNull { it.film.key == film.key }
        val parsed = when {
            preset?.asset != null -> context.assets.open(preset.asset).use(Cube::readPacked)
            preset?.imported == true -> File(directory, film.key + ".clut").inputStream().use(Cube::readPacked)
            film.look != null -> Cube.fromLook(film.look)
            else -> context.assets.open("luts/${film.key}.cube").reader().use(Cube::parse)
        }
        cache[film.key] = parsed
        while (cache.size > 8) cache.remove(cache.keys.first())
        return parsed
    }

    suspend fun importDocuments(uris: List<Uri>, fallback: RecordingMedium, tree: Boolean = false): ImportReport {
        var added = 0; var duplicate = 0; var ignored = 0; var processed = 0
        val readBudget = ImportReadBudget(512L * 1024 * 1024)
        val errors = mutableListOf<String>()
        suspend fun one(name: String, input: InputStream) {
            currentCoroutineContext().ensureActive()
            if (++processed > 1500) throw ImportLimitException("Too many files (1500 maximum)")
            val raw = readLimited(input, 24 * 1024 * 1024)
            val sha = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it.toInt() and 255) }
            val key = "user-$sha"
            if (imported.containsKey(key) || builtins.any { it.hash == sha }) { duplicate++; return }
            val text = raw.toString(Charsets.UTF_8)
            val cube = Cube.parse(text.reader())
            val recognized = known.optJSONObject(sha)
            val category = recognized?.optString("category").orEmpty()
            val label = name.substringAfterLast('/').substringAfterLast('\\').substringBeforeLast('.').trim().take(100)
            require(label.isNotBlank()) { "Missing file name" }
            val basis = InputBasis.inspect(name, text.take(16384))
            val inputBasis = recognized?.optString("input").takeUnless { it.isNullOrBlank() } ?: basis.description
            val needsAdapter = basis.needsAdapter || category == "技术转换" ||
                Regex("V-Log|Cinelike D2|Portrait", RegexOption.IGNORE_CASE).containsMatchIn(inputBasis)
            val medium = mediumFor(category, label, if (cameraFor(label) != null) RecordingMedium.SD else fallback)
            val brand = recognized?.optString("brand").takeUnless { it.isNullOrBlank() } ?: "我的导入"
            val film = Film(key, label, brand, if (medium == RecordingMedium.SD) "数码风格" else if (medium == RecordingMedium.INSTANT) "彩色即显片" else "导入胶片风格",
                100, if (medium == RecordingMedium.FILM) "自定义" else medium.title, null, null, "用户本地导入 · $name", "", "local:$sha")
            val preset = LutPreset(film, medium, if (medium == RecordingMedium.SD) cameraFor(label + " " + brand) else null,
                inputBasis, needsAdapter, true, recognized?.optString("group").takeUnless { it.isNullOrBlank() } ?: label, hash = sha)
            val target = File(directory, "$key.clut")
            val temp = File(directory, "$key.pending")
            try {
                DataOutputStream(temp.outputStream()).use { output -> output.writeInt(cube.size); output.write(cube.rgb) }
                replaceFile(temp, target)
                imported[key] = preset
                saveIndex()
            } catch (error: Exception) { imported.remove(key); target.delete(); throw error }
            finally { temp.delete() }
            added++
        }
        suspend fun document(uri: Uri, name: String) {
            currentCoroutineContext().ensureActive()
            if (name.endsWith(".zip", true)) {
                try {
                    checkNotNull(context.contentResolver.openInputStream(uri)).use { stream ->
                        ZipInputStream(stream.buffered()).use { zip ->
                            var count = 0
                            while (true) {
                                val entry = zip.nextEntry ?: break
                                require(++count <= 2500) { "ZIP contains too many entries" }
                                val bounded = BudgetedLutInput(zip, 24L * 1024 * 1024, readBudget)
                                if (!entry.isDirectory && entry.name.endsWith(".cube", true)) {
                                    runCatching { one(entry.name, bounded) }.onFailure {
                                        if (it is CancellationException || it is ImportLimitException) throw it
                                        errors += entry.name.takeLast(80) + ": " + it.message
                                    }
                                } else { ignored++ }
                                val drain = ByteArray(16384)
                                while (bounded.read(drain) != -1) currentCoroutineContext().ensureActive()
                                zip.closeEntry()
                            }
                        }
                    }
                } catch (error: Exception) {
                    if (error is CancellationException || error is ImportLimitException) throw error
                    errors += name + ": " + error.message
                }
            } else if (name.endsWith(".cube", true)) {
                runCatching { checkNotNull(context.contentResolver.openInputStream(uri)).use {
                    one(name, BudgetedLutInput(it, 24L * 1024 * 1024, readBudget))
                } }.onFailure {
                    if (it is CancellationException || it is ImportLimitException) throw it
                    errors += name.takeLast(80) + ": " + it.message
                }
            } else ignored++
        }
        suspend fun walk(uri: Uri, depth: Int) {
            require(depth <= 12) { "Directory nesting exceeds 12" }
            val id = DocumentsContract.getDocumentId(uri)
            val children = DocumentsContract.buildChildDocumentsUriUsingTree(uri, id)
            context.contentResolver.query(children, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME, DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { cursor ->
                while (cursor.moveToNext()) {
                    currentCoroutineContext().ensureActive()
                    val child = DocumentsContract.buildDocumentUriUsingTree(uri, cursor.getString(0))
                    if (cursor.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) walk(child, depth + 1)
                    else document(child, cursor.getString(1))
                }
            }
        }
        try {
            for (uri in uris) {
                if (tree) walk(DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)), 0)
                else {
                    val name = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                        if (it.moveToFirst()) it.getString(0) else null
                    } ?: uri.lastPathSegment.orEmpty()
                    document(uri, name)
                }
            }
        } finally { saveIndex() }
        return ImportReport(added, duplicate, errors.take(30), ignored)
    }

    private fun saveIndex() {
        val records = JSONArray()
        imported.values.forEach { p -> records.put(JSONObject().apply {
            put("id", p.film.key); put("label", p.film.label); put("brand", p.film.brand)
            put("medium", p.medium.name); put("camera", p.camera?.name ?: "")
            put("input", p.input); put("needsAdapter", p.needsAdapter); put("group", p.group)
            put("hash", p.hash); put("credit", p.film.credit)
            put("curator", p.curator); put("variant", p.variant); put("cameras", JSONArray(p.cameras.map { it.name }))
        }) }
        val temp = File(directory, "index.pending")
        temp.writeText(records.toString())
        replaceFile(temp, index)
    }

    private fun fromJson(j: JSONObject, user: Boolean): LutPreset {
        require(!user || j.getString("id").matches(Regex("user-[0-9a-f]{64}")))
        val medium = RecordingMedium.valueOf(j.getString("medium"))
        val camera = DigitalCamera.entries.firstOrNull { it.name == j.optString("camera") }
        val cameras = j.optJSONArray("cameras")?.let { array ->
            (0 until array.length()).mapNotNull { n -> DigitalCamera.entries.firstOrNull { it.name == array.optString(n) } }.toSet()
        } ?: camera?.let(::setOf).orEmpty()
        val film = Film(j.getString("id"), j.getString("label"), j.getString("brand"),
            if (j.optBoolean("mono")) "黑白风格" else when (medium) {
                RecordingMedium.INSTANT -> "彩色即显片"
                RecordingMedium.FILM -> "导入胶片风格"
                RecordingMedium.SD -> "数码风格"
            },
            100, if (medium == RecordingMedium.FILM) "自定义" else medium.title, null, null,
            j.optString("credit", "用户提供的本地 LUT · 来源未核验"), "", "local:" + j.optString("hash"))
        val stock = if (medium == RecordingMedium.FILM) identifyFilmStock(film, j.optString("group")) else null
        return LutPreset(if (stock == null) film else film.copy(iso = stock.iso), medium, camera,
            j.getString("input"), j.optBoolean("needsAdapter"), user,
            j.optString("group", film.label), j.optString("asset").ifBlank { null }, j.optString("hash"),
            j.optString("curator"), j.optString("variant"), cameras)
    }

    private fun readLimited(input: InputStream, max: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(16384)
        while (true) {
            val count = input.read(buffer)
            if (count == -1) break
            if (output.size().toLong() + count > max) throw ImportLimitException("CUBE exceeds 24 MB")
            output.write(buffer, 0, count)
        }
        return output.toByteArray()
    }

    private fun replaceFile(source: File, target: File) {
        try { Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
        catch (_: AtomicMoveNotSupportedException) { Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
    }
}
