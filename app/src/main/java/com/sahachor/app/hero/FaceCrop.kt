package com.sahachor.app.hero

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.graphics.PointF
import android.media.ExifInterface
import android.media.FaceDetector
import android.net.Uri
import java.io.File
import kotlin.math.max
import kotlin.math.min

/** Takes the user's photo, finds the face (the phone's own detector, no internet) and makes a small square picture around it. */
object FaceCrop {
    const val SIDE = 512

    /** Returns the square picture and whether a face was found (when not, the middle of the photo is used). */
    fun fromUri(ctx: Context, uri: Uri): Pair<Bitmap, Boolean>? {
        val src = decode(ctx, uri) ?: return null
        val face = findFace(src)
        val (cx, cy, side) = face ?: Triple(src.width / 2f, src.height / 2f, min(src.width, src.height).toFloat())
        val half = side / 2f
        val left = (cx - half).coerceIn(0f, max(0f, src.width - side))
        val top = (cy - half).coerceIn(0f, max(0f, src.height - side))
        val s = min(side, min(src.width, src.height).toFloat()).toInt().coerceAtLeast(2)
        val square = Bitmap.createBitmap(src, left.toInt(), top.toInt(), min(s, src.width - left.toInt()), min(s, src.height - top.toInt()))
        return Pair(Bitmap.createScaledBitmap(square, SIDE, SIDE, true), face != null)
    }

    private fun decode(ctx: Context, uri: Uri): Bitmap? {
        val cr = ctx.contentResolver
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0) return null
        var sample = 1
        while (max(bounds.outWidth, bounds.outHeight) / sample > 1800) sample *= 2
        val bmp = cr.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return null
        val orientation = try { cr.openInputStream(uri)?.use { ExifInterface(it).getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) } } catch (e: Exception) { null }
        val deg = when (orientation) { ExifInterface.ORIENTATION_ROTATE_90 -> 90f; ExifInterface.ORIENTATION_ROTATE_180 -> 180f; ExifInterface.ORIENTATION_ROTATE_270 -> 270f; else -> 0f }
        return if (deg == 0f) bmp else Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, Matrix().apply { postRotate(deg) }, true)
    }

    /** Centre of the face and the side of the square to cut, in the picture's pixels; null when no face is found. */
    private fun findFace(bmp: Bitmap): Triple<Float, Float, Float>? = try {
        val scale = min(1f, 640f / max(bmp.width, bmp.height))
        val w = ((bmp.width * scale).toInt() / 2) * 2
        val h = (bmp.height * scale).toInt()
        val small = Bitmap.createScaledBitmap(bmp, w, h, true).copy(Bitmap.Config.RGB_565, false)
        val faces = arrayOfNulls<FaceDetector.Face>(1)
        val found = FaceDetector(small.width, small.height, 1).findFaces(small, faces)
        val f = faces[0]
        if (found < 1 || f == null) null else {
            val mid = PointF()
            f.getMidPoint(mid)
            val eyes = f.eyesDistance()
            Triple(mid.x / scale, (mid.y + eyes * 0.35f) / scale, eyes * 3.6f / scale)
        }
    } catch (e: Exception) { null }
}

/** The chosen character photo lives in the app's own files. */
object CharacterStore {
    private fun file(ctx: Context) = File(ctx.filesDir, "character_face.jpg")
    fun has(ctx: Context) = file(ctx).exists()
    fun save(ctx: Context, bmp: Bitmap) { file(ctx).outputStream().use { bmp.compress(Bitmap.CompressFormat.JPEG, 88, it) } }
    fun load(ctx: Context): Bitmap? = if (has(ctx)) BitmapFactory.decodeFile(file(ctx).path) else null
    fun clear(ctx: Context) { file(ctx).delete() }
}
