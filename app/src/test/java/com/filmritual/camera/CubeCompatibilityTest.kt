package com.filmritual.camera

import org.junit.Assert.*
import org.junit.Test

private const val identity3d = "0 0 0\n1 0 0\n0 1 0\n1 1 0\n0 0 1\n1 0 1\n0 1 1\n1 1 1\n"
class CubeCompatibilityTest {
    @Test fun commonEncodingsAndByteOrdersGiveTheSameColors() {
        val text = "# 中文注释\nTITLE \"Look\"\nLUT_3D_SIZE 2\n$identity3d"
        for (charset in listOf(Charsets.UTF_8, Charsets.UTF_16, Charsets.UTF_16LE, Charsets.UTF_16BE, java.nio.charset.Charset.forName("GB18030"))) {
            val cube = CubeReader.parse(decodeCube(text.toByteArray(charset)))
            assertEquals(charset.name(), listOf(64, 128, 191), cube.sample(.25f, .5f, .75f))
        }
    }
    @Test fun normalizesCaseCsvSemicolonsAndDecimalCommas() {
        for (rows in listOf(identity3d.replace(' ', ','), identity3d.replace(' ', ';'), identity3d.replace("0", "0,0").replace("1", "1,0"))) {
            val cube = Cube.parse(("lut_3d_size = 2\r\n" + rows).reader())
            assertEquals(listOf(255, 0, 128), cube.sample(1f, 0f, .5f))
        }
    }
    @Test fun completeHeaderlessGridCanBeDetectedWithoutGuessingMissingRows() {
        assertEquals(2, Cube.parse(identity3d.reader()).size)
        assertEquals(listOf(255, 0, 128), Cube.parse(identity3d.reader()).sample(1f, 0f, .5f))
        assertThrows(IllegalArgumentException::class.java) { Cube.parse(identity3d.substringBeforeLast("1 1 1").reader()) }
    }
    @Test fun adobeDomainsAndResolveRangesAreBakedIntoPhoneInput() {
        val adobe = Cube.parse(("DOMAIN_MIN -1 0 0\nDOMAIN_MAX 1 2 1\nLUT_3D_SIZE 2\n" + identity3d).reader())
        assertEquals(listOf(128, 128, 128), adobe.sample(0f, 1f, .5f))
        val resolve = Cube.parse(("LUT_3D_INPUT_RANGE 0 2\nLUT_3D_SIZE 2\n" + identity3d).reader())
        assertEquals(listOf(128, 64, 0), resolve.sample(1f, .5f, 0f))
    }
    @Test fun oneDimensionalAndShaperThenCubeHaveTheCorrectOrder() {
        val one = "LUT_1D_SIZE 2\n1 0 0\n0 1 1\n"
        assertEquals(listOf(191, 128, 191), Cube.parse(one.reader()).sample(.25f, .5f, .75f))
        val combined = "LUT_1D_SIZE 2\nLUT_3D_SIZE 2\n1 0 0\n0 1 1\n" + identity3d
        assertEquals(listOf(191, 128, 191), Cube.parse(combined.reader()).sample(.25f, .5f, .75f))
        val scalar = Cube.parse("LUT_1D_SIZE 2\n0\n1\n".reader())
        assertEquals(listOf(64, 128, 191), scalar.sample(.25f, .5f, .75f))
    }
    @Test fun rangesApplySeparatelyBeforeAndAfterShaper() {
        val cube = Cube.parse(("LUT_1D_SIZE 2\nLUT_1D_INPUT_RANGE 0 2\nLUT_3D_SIZE 2\nLUT_3D_INPUT_RANGE 0 0.5\n0 0 0\n1 1 1\n" + identity3d).reader())
        assertEquals(listOf(64, 128, 191), cube.sample(.25f, .5f, .75f))
        val extended = Cube.parse(("LUT_1D_SIZE 2\nLUT_3D_SIZE 2\nLUT_3D_INPUT_RANGE -1 3\n-1 -1 -1\n3 3 3\n" + identity3d).reader())
        assertEquals(listOf(64, 128, 191), extended.sample(.25f, .5f, .75f))
    }
    @Test fun largerSourceGridsAreResampledToTheSupportedTextureSize() {
        val source = buildString {
            append("LUT_3D_SIZE 66\n")
            for (b in 0..65) for (g in 0..65) for (r in 0..65)
                append(r / 65f).append(' ').append(g / 65f).append(' ').append(b / 65f).append('\n')
        }
        val cube = Cube.parse(source.reader())
        assertEquals(65, cube.size)
        assertEquals(listOf(64, 128, 191), cube.sample(.25f, .5f, .75f))
    }
    @Test fun malformedAndAmbiguousFilesRemainErrors() {
        for (text in listOf("LUT_3D_SIZE 999999999\n", "LUT_3D_SIZE 2\nNaN 0 0\n", "LUT_1D_SIZE 2\n0 0 0\n",
            "LUT_3D_SIZE 2\nDOMAIN_MAX 0 1 1\n$identity3d", "LUT_3D_SIZE 2\nLUT_3D_INPUT_RANGE 1 0\n$identity3d",
            "LUT_3D_SIZE 2\nDOMAIN_MAX 1 1 1\nLUT_3D_INPUT_RANGE 0 2\n$identity3d")) {
            assertThrows(text.take(50), IllegalArgumentException::class.java) { Cube.parse(text.reader()) }
        }
    }
}
