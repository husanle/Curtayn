package com.filmritual.camera

import java.io.ByteArrayInputStream
import java.io.DataOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import org.junit.Assert.*
import org.junit.Test

class DuoLutAssetsTest {
    @Test fun everyPreloadedLutHasValidDimensionsAndCompleteData() {
        val root = listOf(File("src/main/assets"), File("app/src/main/assets")).first(File::isDirectory)
        val metadata = File(root, "duo/looks.json").readText()
        val paths = Regex("\"asset\"\\s*:\\s*\"([^\"]+)\"").findAll(metadata).map { it.groupValues[1] }.toList()
        assertEquals(13, paths.size)
        for (path in paths) {
            val cube = File(root, path).inputStream().use(Cube::readPacked)
            assertEquals(path, 33, cube.size)
            assertEquals(33 * 33 * 33 * 3, cube.rgb.size)
            if (path.contains("acros") || path.contains("-bw") || path.contains("hibw")) {
                val grey = cube.sample(.9f, .3f, .12f)
                assertTrue(path, grey.max() - grey.min() <= 3)
            }
        }
    }
    @Test(expected = IllegalArgumentException::class)
    fun trailingPackedDataIsRejected() {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { it.writeInt(2); it.write(ByteArray(25)) }
        Cube.readPacked(ByteArrayInputStream(output.toByteArray()))
    }
    @Test(expected = IllegalArgumentException::class)
    fun oversizedPackedDimensionsAreRejectedBeforeAllocation() {
        val output = ByteArrayOutputStream()
        DataOutputStream(output).use { it.writeInt(Int.MAX_VALUE) }
        Cube.readPacked(ByteArrayInputStream(output.toByteArray()))
    }
}
