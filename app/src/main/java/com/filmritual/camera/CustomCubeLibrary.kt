package com.filmritual.camera

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap

data class CustomCube(val film: Film, val input: InputBasis, val hash: String, val inputHeader: String = "")
data class CubeImportReport(val added: List<String>, val duplicates: Int, val ignored: Int, val errors: List<String>)
private class CubeImportLimit(message: String) : IOException(message)

/** Private, validated CUBE copies. The renderer reads only a small packed RGB8 cache. */
class CustomCubeLibrary(private val context: Context) {
    private val directory = File(context.filesDir, "custom-cubes").apply { mkdirs() }
    private val index = File(directory, "index.json")
    private val records = ConcurrentHashMap<String, CustomCube>()
    private val cache = linkedMapOf<String, Cube>()
    private val deleted = ConcurrentHashMap.newKeySet<String>()
    private val adapters by lazy { context.assets.open("phone-input/index.json").bufferedReader().use { JSONObject(it.readText()) } }
    private fun inputBasis(hash: String, name: String, header: String, previous: InputBasis? = null): InputBasis {
        adapters.optJSONObject(hash)?.let { return InputBasis(it.getString("input"), false) }
        if (Regex("Pre-LUT|Std_WDR", RegexOption.IGNORE_CASE).containsMatchIn(name))
            return InputBasis("这是前置转换 LUT，需要搭配对应调色流程。", true)
        return if (header.isNotBlank()) InputBasis.inspect(name, header)
            else previous?.let { InputBasis.reassessStored(it.description, it.needsAdapter) }
                ?: InputBasis.inspect(name, "")
    }

    fun load(): List<CustomCube> {
        if (index.isFile) runCatching { JSONArray(index.readText()) }.getOrNull()?.let { array ->
            for (i in 0 until array.length()) runCatching {
                val item = array.getJSONObject(i)
                val hash = item.getString("hash").also { require(it.matches(Regex("[0-9a-f]{64}"))) }
                val key = "cube-$hash"
                if (File(directory, "$key.clut").isFile) {
                    val header = item.optString("inputHeader")
                    records[key] = preset(hash, item.getString("label"), item.optString("source"),
                        inputBasis(hash, item.getString("label"), header,
                            InputBasis(item.getString("input"), item.optBoolean("needsAdapter"))), header)
                }
            }
        }
        return presets()
    }

    fun presets(): List<CustomCube> = records.values.sortedBy { it.film.label }
    fun find(film: Film): CustomCube? = records[film.key]

    @Synchronized fun delete(key: String): Boolean {
        val previous = records.remove(key) ?: return false
        try {
            saveIndex()
            val file = File(directory, "$key.clut")
            check(!file.exists() || file.delete()) { "无法删除本地 CUBE" }
        } catch (error: Exception) { records[key] = previous; saveIndex(); throw error }
        cache.remove(key); deleted += key
        return true
    }

    @Synchronized fun cube(film: Film): Cube {
        if (film.key in deleted) return cube(Film.EKTAR)
        cache.remove(film.key)?.let { cache[film.key] = it; return it }
        val parsed = when {
            film.isCustomCube -> {
                require(records.containsKey(film.key)) { "CUBE is not in the local library" }
                val preset = checkNotNull(records[film.key])
                val asset = adapters.optJSONObject(preset.hash)?.getString("asset")
                if (asset != null) context.assets.open(asset).use(Cube::readPacked)
                else File(directory, film.key + ".clut").inputStream().use(Cube::readPacked)
            }
            film.look != null -> Cube.fromLook(film.look)
            else -> context.assets.open("luts/${film.key}.cube").reader().use(Cube::parse)
        }
        cache[film.key] = parsed
        while (cache.size > 8) cache.remove(cache.keys.first())
        return parsed
    }

    suspend fun importFiles(uris: List<Uri>): CubeImportReport {
        val added = mutableListOf<String>()
        val errors = mutableListOf<String>()
        var duplicates = 0
        var ignored = 0
        var total = 0L
        suspend fun read(input: InputStream): ByteArray {
            val output = ByteArrayOutputStream()
            val buffer = ByteArray(16384)
            while (true) {
                currentCoroutineContext().ensureActive()
                val count = input.read(buffer)
                if (count == -1) break
                total += count
                if (total > 128L * 1024 * 1024) throw CubeImportLimit("本次导入超过 128 MiB")
                if (output.size().toLong() + count > 24L * 1024 * 1024) throw CubeImportLimit("单个 CUBE 超过 24 MiB")
                output.write(buffer, 0, count)
            }
            return output.toByteArray()
        }
        try {
            for ((i, uri) in uris.withIndex()) {
                currentCoroutineContext().ensureActive()
                if (i >= 100) throw CubeImportLimit("一次最多导入 100 个 CUBE")
                var name = uri.lastPathSegment.orEmpty().substringAfterLast('/').substringAfterLast('\\').takeLast(1024)
                try {
                    val displayName = if (uri.scheme == "content") runCatching {
                        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                            val column = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (column >= 0 && cursor.moveToFirst()) cursor.getString(column) else null
                        }
                    }.getOrNull() else null
                    displayName?.takeIf(String::isNotBlank)?.let { name = it.substringAfterLast('/').substringAfterLast('\\').takeLast(1024) }
                    if (!name.endsWith(".cube", true)) { ignored++; continue }
                    val raw = checkNotNull(context.contentResolver.openInputStream(uri)).use { read(it) }
                    val hash = MessageDigest.getInstance("SHA-256").digest(raw).joinToString("") { "%02x".format(it.toInt() and 255) }
                    val key = "cube-$hash"
                    val text = decodeCube(raw)
                    val header = text.take(16384)
                    val previous = records[key]
                    if (previous != null) {
                        records[key] = previous.copy(input = inputBasis(hash, name, header), inputHeader = header)
                        saveIndex(); duplicates++; continue
                    }
                    val parsed = Cube.parse(text.reader())
                    val label = name.substringBeforeLast('.').trim().take(100).also { require(it.isNotBlank()) }
                    val preset = preset(hash, label, name, inputBasis(hash, name, header), header)
                    val pending = File(directory, "$key.pending")
                    val target = File(directory, "$key.clut")
                    try {
                        DataOutputStream(pending.outputStream()).use { output -> output.writeInt(parsed.size); output.write(parsed.rgb) }
                        replace(pending, target)
                        records[key] = preset
                        saveIndex()
                    } catch (error: Exception) {
                        records.remove(key); target.delete(); throw error
                    } finally { pending.delete() }
                    deleted.remove(key)
                    added += key
                } catch (error: Exception) {
                    if (error is CancellationException || error is CubeImportLimit) throw error
                    errors += name + ": " + (error.message ?: "无效 CUBE 文件")
                }
            }
        } catch (limit: CubeImportLimit) {
            errors += limit.message.orEmpty()
        } finally { saveIndex() }
        return CubeImportReport(added, duplicates, ignored, errors.take(20))
    }

    private fun preset(hash: String, label: String, source: String, basis: InputBasis, header: String) = CustomCube(
        Film("cube-$hash", label, "我的 CUBE", "自定义 CUBE", 100, "自定义 LUT", null, null,
            source, "", "local:$hash"), basis, hash, header)

    private fun saveIndex() {
        val array = JSONArray()
        records.values.forEach { preset -> array.put(JSONObject().apply {
            put("hash", preset.hash); put("label", preset.film.label); put("source", preset.film.credit)
            put("input", preset.input.description); put("needsAdapter", preset.input.needsAdapter)
            put("inputHeader", preset.inputHeader)
        }) }
        val pending = File(directory, "index.pending")
        pending.writeText(array.toString())
        replace(pending, index)
    }

    private fun replace(source: File, target: File) {
        try { Files.move(source.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING) }
        catch (_: AtomicMoveNotSupportedException) { Files.move(source.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING) }
    }
}
