package com.sahachor.app.hero

import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/**
 * Puts a person's photo on the front of the hologram character's head.
 * The head of the 3D model is a sphere that reads a 1024x512 map (left to right = all the way around, top to bottom = pole to pole,
 * the front of the face is the middle). Pure maths on pixel arrays, so it is unit-tested.
 */
object FaceTexture {
    const val W = 1024
    const val H = 512
    private const val DARK = 0xFF0B1620.toInt()
    private const val HEAD_X = 0.88 // the head is a little narrower and taller than a sphere (scale 0.88, 1.12 in the model)

    /** photo: a square picture of side n (ARGB pixels). hologram = tint it cyan like the rest of the scene. */
    fun build(photo: IntArray, n: Int, hologram: Boolean = true, fill: Float = 0.92f): IntArray {
        require(n > 1 && photo.size == n * n) { "photo must be a square" }
        val out = IntArray(W * H)
        for (y in 0 until H) {
            val lat = (0.5 - (y + 0.5) / H) * Math.PI
            val cl = cos(lat)
            val sl = sin(lat)
            for (x in 0 until W) {
                val lon = ((x + 0.5) / W - 0.5) * 2.0 * Math.PI
                if (abs(lon) > Math.PI / 2) { out[y * W + x] = DARK; continue } // the back of the head stays dark
                val sx = HEAD_X * cl * sin(lon) / 1.12          // position on the screen when seen from the front, in photo widths
                val fx = (sx / fill + 1.0) / 2.0 * (n - 1)
                val fy = (1.0 - sl / fill) / 2.0 * (n - 1)
                if (fx < 0 || fy < 0 || fx > n - 1 || fy > n - 1) { out[y * W + x] = DARK; continue }
                val c = sample(photo, n, fx, fy)
                out[y * W + x] = if (hologram) tint(c, y) else c or (0xFF shl 24)
            }
        }
        return out
    }

    private fun sample(p: IntArray, n: Int, fx: Double, fy: Double): Int {
        val x0 = fx.toInt().coerceIn(0, n - 2)
        val y0 = fy.toInt().coerceIn(0, n - 2)
        val tx = (fx - x0).coerceIn(0.0, 1.0)
        val ty = (fy - y0).coerceIn(0.0, 1.0)
        fun ch(shift: Int): Int {
            val a = (p[y0 * n + x0] shr shift) and 255
            val b = (p[y0 * n + x0 + 1] shr shift) and 255
            val c = (p[(y0 + 1) * n + x0] shr shift) and 255
            val d = (p[(y0 + 1) * n + x0 + 1] shr shift) and 255
            return ((a * (1 - tx) + b * tx) * (1 - ty) + (c * (1 - tx) + d * tx) * ty).toInt()
        }
        return (ch(16) shl 16) or (ch(8) shl 8) or ch(0)
    }

    /** Cyan hologram look: brightness only, a little contrast, faint scan lines. */
    private fun tint(c: Int, y: Int): Int {
        val r = (c shr 16) and 255
        val g = (c shr 8) and 255
        val b = c and 255
        val l = (0.299 * r + 0.587 * g + 0.114 * b) / 255.0
        var v = ((l - 0.10) * 1.30).coerceIn(0.0, 1.0)
        if (y % 4 == 0) v *= 0.82
        val rr = (v * 0.45 * 255 + 12).toInt().coerceIn(0, 255)
        val gg = (v * 0.95 * 255 + 20).toInt().coerceIn(0, 255)
        val bb = (v * 255 + 28).toInt().coerceIn(0, 255)
        return (0xFF shl 24) or (rr shl 16) or (gg shl 8) or bb
    }
}
