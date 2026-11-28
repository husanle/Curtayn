package com.filmritual.camera

import java.nio.ByteBuffer
import java.nio.charset.Charset
import java.nio.charset.CodingErrorAction
import kotlin.math.floor
import kotlin.math.roundToInt

/** Decode common editor exports without interpreting byte order as color data. */
internal fun decodeCube(bytes: ByteArray): String {
    fun decode(charset: Charset, strict: Boolean = true) = charset.newDecoder()
        .onMalformedInput(if (strict) CodingErrorAction.REPORT else CodingErrorAction.REPLACE)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(bytes)).toString().removePrefix("\uFEFF")
    if (bytes.size >= 2) {
        if (bytes[0] == 0xff.toByte() && bytes[1] == 0xfe.toByte()) return decode(Charsets.UTF_16LE)
        if (bytes[0] == 0xfe.toByte() && bytes[1] == 0xff.toByte()) return decode(Charsets.UTF_16BE)
        val pairs = minOf(bytes.size / 2, 128)
        if (pairs >= 8) {
            if ((0 until pairs).count { bytes[it * 2 + 1] == 0.toByte() } > pairs * .6) return decode(Charsets.UTF_16LE)
            if ((0 until pairs).count { bytes[it * 2] == 0.toByte() } > pairs * .6) return decode(Charsets.UTF_16BE)
        }
    }
    return runCatching { decode(Charsets.UTF_8) }.getOrElse {
        runCatching { decode(Charset.forName("GB18030")) }.getOrElse { decode(Charset.forName("windows-1252")) }
    }
}

/** Adobe/Resolve 3D, 1D and shaper+3D; imported curves are baked into the SDR grid. */
internal object CubeReader {
    private val whitespace = Regex("\\s+")
    private val separators = Regex("[\\s,;]+")
    private val assignment = Regex("^([A-Za-z_][A-Za-z_0-9]*)\\s*[:=]\\s*")
    private const val MAX_VALUES = (128 * 128 * 128 + 65536) * 3

    fun parse(text: String): Cube {
        var one = 0; var three = 0; var count = 0
        var values = FloatArray(0)
        var domainMin = floatArrayOf(0f, 0f, 0f)
        var domainMax = floatArrayOf(1f, 1f, 1f)
        var hasDomain = false
        var range1: FloatArray? = null; var range3: FloatArray? = null
        val seen = mutableSetOf<String>()
        fun number(value: String): Float = value.replace(',', '.').toFloatOrNull()?.takeIf { it.isFinite() }
            ?: throw IllegalArgumentException("无效数值：$value")
        text.lineSequence().forEachIndexed { row, raw ->
            val cleaned = raw.substringBefore('#').substringBefore("//").trim().trimStart('\uFEFF')
            if (cleaned.isBlank()) return@forEachIndexed
            val line = assignment.replaceFirst(cleaned, "$1 ")
            var fields = line.split(whitespace)
            val key = fields[0].uppercase().trimEnd(':', '=')
            try {
                when (key) {
                    "TITLE" -> Unit
                    "LUT_1D_SIZE", "LUT1D_SIZE", "LUT_3D_SIZE", "LUT3D_SIZE" -> {
                        require(count == 0 && fields.size == 2) { "尺寸声明必须在数据前" }
                        val isOne = key.contains("1D")
                        require(if (isOne) one == 0 else three == 0) { "重复尺寸声明" }
                        val size = fields[1].toInt()
                        require(size in 2..if (isOne) 65536 else 128) { "1D 支持 2–65536，3D 支持 2–128 阶" }
                        if (isOne) one = size else three = size
                    }
                    "DOMAIN_MIN", "DOMAIN_MAX" -> {
                        require(count == 0 && seen.add(key) && fields.size == 4) { "无效或重复 DOMAIN" }
                        hasDomain = true
                        val bound = fields.drop(1).map(::number).toFloatArray()
                        if (key == "DOMAIN_MIN") domainMin = bound else domainMax = bound
                    }
                    "LUT_1D_INPUT_RANGE", "LUT_3D_INPUT_RANGE" -> {
                        require(count == 0 && seen.add(key) && fields.size == 3) { "无效或重复 INPUT_RANGE" }
                        val bound = fields.drop(1).map(::number).toFloatArray()
                        require(bound[1] > bound[0]) { "输入范围上限必须大于下限" }
                        if (key.contains("1D")) range1 = bound else range3 = bound
                    }
                    else -> {
                        if (fields.size != 3 || fields.any { it.replace(',', '.').toFloatOrNull() == null }) fields = line.split(separators)
                        if (fields.size == 1 && one > 0 && three == 0) fields = List(3) { fields[0] }
                        require(fields.size == 3) { "每行需要三个 RGB 数值，无法识别：${fields[0].take(40)}" }
                        val capacity = if (one > 0 || three > 0) (one + three * three * three) * 3 else 65 * 65 * 65 * 3
                        require(count <= capacity - 3 && count <= MAX_VALUES - 3) { "数据行多于声明尺寸" }
                        if (values.isEmpty()) values = FloatArray(if (one > 0 || three > 0) capacity else 4096)
                        if (count + 3 > values.size) values = values.copyOf(minOf(capacity, values.size * 2))
                        for (field in fields) values[count++] = number(field)
                    }
                }
            } catch (error: Exception) { throw IllegalArgumentException("CUBE 第 ${row + 1} 行：${error.message}", error) }
        }
        require((0..2).all { domainMax[it] > domainMin[it] }) { "DOMAIN 上限必须大于下限" }
        if (one == 0 && three == 0) {
            three = (2..65).firstOrNull { it * it * it * 3 == count }
                ?: throw IllegalArgumentException("缺少尺寸声明，无法确定完整 3D 网格")
        }
        require(count == (one + three * three * three) * 3) { "CUBE 数据不完整：需要 ${(one + three * three * three)} 行，实际 ${count / 3} 行" }
        require(range1 == null || one > 0) { "1D 输入范围缺少对应 1D 数据" }
        require(range3 == null || three > 0) { "3D 输入范围缺少对应 3D 数据" }
        val firstRange = if (one > 0) range1 else range3
        if (hasDomain && firstRange != null) require((0..2).all { domainMin[it] == firstRange[0] && domainMax[it] == firstRange[1] }) {
            "DOMAIN 与 INPUT_RANGE 冲突"
        }
        fun packed(value: Float) = (value.coerceIn(0f, 1f) * 255).roundToInt().toByte()
        val unitDomain = (0..2).all { domainMin[it] == 0f && domainMax[it] == 1f }
        if (one == 0 && three <= 65 && unitDomain && (range3 == null || range3!!.contentEquals(floatArrayOf(0f, 1f)))) {
            return Cube(three, ByteArray(count) { packed(values[it]) })
        }
        fun normalized(value: Float, low: Float, high: Float) =
            ((value.toDouble() - low) / (high.toDouble() - low)).coerceIn(0.0, 1.0).toFloat()
        fun shape(value: Float, channel: Int): Float {
            val range = range1
            val position = (if (range != null) normalized(value, range[0], range[1])
                else normalized(value, domainMin[channel], domainMax[channel])) * (one - 1)
            val low = floor(position).toInt(); val high = minOf(low + 1, one - 1)
            val a = values[low * 3 + channel]; val b = values[high * 3 + channel]
            return a + (b - a) * (position - low)
        }
        fun lookup(r: Float, g: Float, b: Float, channel: Int): Float {
            val range = range3
            fun axis(value: Float, c: Int) = (if (range != null) normalized(value, range[0], range[1])
                else if (one > 0) value.coerceIn(0f, 1f)
                else normalized(value, domainMin[c], domainMax[c])) * (three - 1)
            val x = axis(r, 0); val y = axis(g, 1); val z = axis(b, 2)
            val ix = floor(x).toInt(); val iy = floor(y).toInt(); val iz = floor(z).toInt()
            val fx = x - ix; val fy = y - iy; val fz = z - iz
            var result = 0f
            for (corner in 0..7) {
                val cx = corner and 1 != 0; val cy = corner and 2 != 0; val cz = corner and 4 != 0
                val dx = if (cx) minOf(ix + 1, three - 1) else ix
                val dy = if (cy) minOf(iy + 1, three - 1) else iy
                val dz = if (cz) minOf(iz + 1, three - 1) else iz
                val weight = (if (cx) fx else 1 - fx) * (if (cy) fy else 1 - fy) * (if (cz) fz else 1 - fz)
                result += values[one * 3 + 3 * (dx + three * (dy + three * dz)) + channel] * weight
            }
            return result
        }
        val edge = 65
        val result = ByteArray(edge * edge * edge * 3)
        var offset = 0
        for (b in 0 until edge) for (g in 0 until edge) for (r in 0 until edge) {
            val red = if (one > 0) shape(r / 64f, 0) else r / 64f
            val green = if (one > 0) shape(g / 64f, 1) else g / 64f
            val blue = if (one > 0) shape(b / 64f, 2) else b / 64f
            result[offset++] = packed(if (three > 0) lookup(red, green, blue, 0) else red)
            result[offset++] = packed(if (three > 0) lookup(red, green, blue, 1) else green)
            result[offset++] = packed(if (three > 0) lookup(red, green, blue, 2) else blue)
        }
        return Cube(edge, result)
    }
}
