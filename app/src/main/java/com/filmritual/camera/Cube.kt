package com.filmritual.camera

import java.io.Reader
import java.io.InputStream
import java.io.DataInputStream
import kotlin.math.floor
import kotlin.math.roundToInt

class Cube(val size: Int, val rgb: ByteArray) {
    fun sample(red: Float, green: Float, blue: Float): List<Int> {
        val axes = listOf(red, green, blue).map { it.coerceIn(0f, 1f) * (size - 1) }
        val low = axes.map { floor(it).toInt() }
        val high = low.map { (it + 1).coerceAtMost(size - 1) }
        return (0..2).map { channel ->
            var result = 0f
            for (corner in 0..7) {
                val index = (0..2).map { axis -> if (corner and (1 shl axis) == 0) low[axis] else high[axis] }
                val weight = (0..2).fold(1f) { product, axis ->
                    val fraction = axes[axis] - low[axis]
                    product * if (corner and (1 shl axis) == 0) 1 - fraction else fraction
                }
                val colorOffset = 3 * (index[0] + size * (index[1] + size * index[2])) + channel
                result += (rgb[colorOffset].toInt() and 255) * weight
            }
            result.roundToInt()
        }
    }

    companion object {
        fun readPacked(input: InputStream): Cube = DataInputStream(input.buffered()).use {
            val edge = it.readInt().also { n -> require(n in 2..65) }
            val bytes = ByteArray(edge * edge * edge * 3)
            it.readFully(bytes)
            require(it.read() == -1) { "Invalid packed LUT length" }
            Cube(edge, bytes)
        }

        fun fromLook(look: FilmLook): Cube {
            val edge = 17
            val rgb = ByteArray(edge * edge * edge * 3)
            var position = 0
            val greenWeight = .69f + look.green
            val redWeight = .23f - look.green
            for (b in 0 until edge) for (g in 0 until edge) for (r in 0 until edge) {
                val red = r.toFloat() / (edge - 1)
                val green = g.toFloat() / (edge - 1)
                val blue = b.toFloat() / (edge - 1)
                val luma = red * redWeight + green * greenWeight + blue * .08f
                val toe = luma * (1 - luma)
                val tone = (luma + (luma - .5f) * (look.contrast - 1) * (4 * toe + .15f))
                    .coerceIn(0f, 1f) * (1 - look.fade * 1.3f) + look.fade
                val midtone = toe * 4
                fun channel(input: Float, shift: Float) =
                    ((tone + (input - luma) * look.saturation + shift * midtone).coerceIn(0f, 1f) * 255).roundToInt().toByte()
                rgb[position++] = channel(red, look.warmth)
                rgb[position++] = channel(green, if (look.saturation == 0f) 0f else look.green)
                rgb[position++] = channel(blue, -look.warmth)
            }
            return Cube(edge, rgb)
        }

        fun parse(reader: Reader): Cube = reader.use { CubeReader.parse(it.readText()) }
    }
}
