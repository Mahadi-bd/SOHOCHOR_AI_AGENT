package com.sahachor.app.hero

import org.junit.Assert.*
import org.junit.Test

class FaceTextureTest {
    private fun solid(n: Int, argb: Int) = IntArray(n * n) { argb }
    private fun px(map: IntArray, x: Int, y: Int) = map[y * FaceTexture.W + x]
    private fun r(c: Int) = (c shr 16) and 255
    private fun g(c: Int) = (c shr 8) and 255
    private fun b(c: Int) = c and 255

    @Test fun mapHasTheSizeOfTheModelsFaceTexture() {
        val m = FaceTexture.build(solid(16, 0xFFFFFFFF.toInt()), 16)
        assertEquals(1024 * 512, m.size)
        assertTrue(m.all { (it ushr 24) == 255 })
    }

    @Test fun theFrontOfTheHeadShowsThePhotoInCyan() {
        val c = px(FaceTexture.build(solid(16, 0xFFFFFFFF.toInt()), 16), 512, 258)
        assertTrue(g(c) > r(c) && b(c) >= g(c))                  // cyan-white, not grey
        assertTrue(b(c) > 150)                                    // bright
    }

    @Test fun theBackOfTheHeadStaysDark() {
        val m = FaceTexture.build(solid(16, 0xFFFFFFFF.toInt()), 16)
        assertTrue(b(px(m, 20, 256)) < 60)
        assertTrue(b(px(m, 1000, 256)) < 60)
    }

    @Test fun leftAndRightOfThePhotoStayOnTheirSides() {
        val n = 32
        val photo = IntArray(n * n) { i -> if (i % n < n / 2) 0xFFFFFFFF.toInt() else 0xFF000000.toInt() } // left half white, right half black
        val m = FaceTexture.build(photo, n, hologram = false)
        val left = px(m, 440, 258)
        val right = px(m, 584, 258)
        assertTrue(r(left) > 200)
        assertTrue(r(right) < 60)
    }

    @Test fun originalColoursCanBeKept() {
        val m = FaceTexture.build(solid(16, 0xFF204080.toInt()), 16, hologram = false)
        assertEquals(0x20, r(px(m, 512, 258)))
        assertEquals(0x80, b(px(m, 512, 258)))
    }
}
