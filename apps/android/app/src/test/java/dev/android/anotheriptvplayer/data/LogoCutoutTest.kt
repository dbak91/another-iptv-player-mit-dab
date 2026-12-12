package dev.android.anotheriptvplayer.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogoCutoutTest {

    @Test
    fun removesOuterWhiteSquareWhilePreservingWhiteCenterInsideCrest() {
        // 11x11 image: white background, red 7x7 square ring at [2..8], white 3x3 center at [4..6].
        val w = 11
        val h = 11
        val white = 0xFFFFFFFF.toInt()
        val red = 0xFFCC0000.toInt()
        val pixels = IntArray(w * h) { white }
        for (y in 2..8) {
            for (x in 2..8) {
                val isBorderOfCrest = x == 2 || x == 8 || y == 2 || y == 8 ||
                    x == 3 || x == 7 || y == 3 || y == 7
                if (isBorderOfCrest) {
                    pixels[y * w + x] = red
                }
            }
        }

        val result = LogoCutout.cutOutWhiteBackground(pixels, w, h)

        assertTrue(result.modified)
        // Trimmed from 11x11 down to 7x7 crest bounds (pad = 0 for small 7px box).
        assertEquals(7, result.width)
        assertEquals(7, result.height)
        // Crest border remains opaque red.
        assertEquals(red, result.pixels[0])
        // Center pixel inside the crest remains opaque white.
        val centerIdx = (result.height / 2) * result.width + (result.width / 2)
        assertEquals(white, result.pixels[centerIdx])
    }

    @Test
    fun cutsOutCornerWhitePixelsAroundDiamondCrestInsideBoundingBox() {
        val w = 11
        val h = 11
        val white = 0xFFFFFFFF.toInt()
        val green = 0xFF008844.toInt()
        val pixels = IntArray(w * h) { white }
        // 7x7 diamond centered at (5, 5) with radius 3 -> bounding box [2..8, 2..8].
        for (y in 0 until h) {
            for (x in 0 until w) {
                if (kotlin.math.abs(x - 5) + kotlin.math.abs(y - 5) <= 3) {
                    pixels[y * w + x] = green
                }
            }
        }

        val result = LogoCutout.cutOutWhiteBackground(pixels, w, h)

        assertTrue(result.modified)
        assertEquals(7, result.width)
        assertEquals(7, result.height)
        // Corner of trimmed 7x7 box (originally (2, 2)) must now be transparent.
        assertEquals(0, (result.pixels[0] ushr 24) and 0xFF)
        // Center of diamond stays opaque green.
        assertEquals(green, result.pixels[3 * result.width + 3])
    }

    @Test
    fun preservesAlreadyTransparentCutOutPng() {
        val w = 10
        val h = 10
        val transparent = 0x00000000
        val blue = 0xFF0044AA.toInt()
        val pixels = IntArray(w * h) { idx ->
            val x = idx % w
            val y = idx / w
            if (x in 2..7 && y in 2..7) blue else transparent
        }

        val result = LogoCutout.cutOutWhiteBackground(pixels, w, h)

        assertFalse(result.modified)
        assertEquals(w, result.width)
        assertEquals(h, result.height)
    }

    @Test
    fun solidWhiteImageFallsBackInsteadOfReturningEmptyTransparentImage() {
        val w = 8
        val h = 8
        val white = 0xFFFFFFFF.toInt()
        val pixels = IntArray(w * h) { white }

        val result = LogoCutout.cutOutWhiteBackground(pixels, w, h)

        assertFalse(result.modified)
        assertEquals(white, result.pixels[0])
    }
}
