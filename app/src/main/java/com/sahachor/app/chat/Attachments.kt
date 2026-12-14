package com.sahachor.app.chat

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.provider.OpenableColumns
import com.sahachor.app.vault.readLimited
import com.sahachor.app.watch.DocxText
import com.sahachor.app.watch.PdfPages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

enum class AttachKind { TEXT, IMAGE, PDF }

/** One file the user attached to a chat message. Text files carry their text; images and PDF pages are sent as pictures. */
class Attached(val name: String, val kind: AttachKind, val text: String?, val images: List<ByteArray>, val note: String?)

sealed class AttachResult {
    class Ok(val file: Attached) : AttachResult()
    class Fail(val message: String) : AttachResult()
}

object AttachmentFormat {
    private val textExt = setOf("txt", "md", "csv", "tsv", "json", "xml", "html", "htm", "log")
    private val imageExt = setOf("jpg", "jpeg", "png", "webp", "gif", "bmp")

    fun ext(name: String) = name.substringAfterLast('.', "").lowercase()

    fun kindFor(name: String): AttachKind? {
        val e = ext(name)
        return when {
            e in textExt || e == "docx" -> AttachKind.TEXT
            e in imageExt -> AttachKind.IMAGE
            e == "pdf" -> AttachKind.PDF
            else -> null
        }
    }

    /** What is saved in the chat for a user message: the typed words plus the readable text of attached files (so follow-up questions still work). */
    fun stored(userText: String, files: List<Attached>): String = buildString {
        append(userText)
        files.forEach { f ->
            append("\n\n📎 ").append(f.name)
            if (f.kind == AttachKind.TEXT) append("\n<<<\n").append(f.text.orEmpty()).append("\n>>>") else append(" (ছবি/PDF পড়া হয়েছে)")
        }
    }

    fun suffix(files: List<Attached>): String = stored("", files)

    private val block = Regex("\n\n📎 ([^\n]+)\n<<<\n[\\s\\S]*?\n>>>")

    /** The same message for the screen: the file text is folded into a one-line note. */
    fun display(content: String, tr: (String) -> String = { it }): String =
        block.replace(content) { tr("\n\n📎 ${it.groupValues[1]} (লেখা পড়া হয়েছে)") }.replace(" (ছবি/PDF পড়া হয়েছে)", tr(" (ছবি/PDF পড়া হয়েছে)"))
}

object AttachmentReader {
    private const val MAX_BYTES = 20 * 1024 * 1024
    private const val MAX_TEXT = 60_000

    suspend fun read(ctx: Context, uri: Uri): AttachResult = withContext(Dispatchers.IO) {
        val cr = ctx.contentResolver
        val name = try {
            cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null }
        } catch (e: Exception) { null } ?: "file"
        val kind = AttachmentFormat.kindFor(name)
            ?: return@withContext AttachResult.Fail("\"$name\": এই ধরনের ফাইল এখনো পড়তে পারি না। চলে: PDF, Word (.docx), ছবি, আর লেখার ফাইল (txt, csv, md, json)।")
        val bytes = try { cr.openInputStream(uri)?.use { readLimited(it, MAX_BYTES) } } catch (e: Exception) { null }
            ?: return@withContext AttachResult.Fail("\"$name\" পড়া যায়নি, অথবা ${MAX_BYTES / 1024 / 1024} MB-এর চেয়ে বড়।")
        when (kind) {
            AttachKind.TEXT -> {
                val text = if (AttachmentFormat.ext(name) == "docx") DocxText.extract(bytes, MAX_TEXT) else String(bytes, Charsets.UTF_8).take(MAX_TEXT)
                if (text.isBlank()) AttachResult.Fail("\"$name\"-এ পড়ার মতো লেখা পাওয়া যায়নি।")
                else AttachResult.Ok(Attached(name, kind, text.trim(), emptyList(), if (text.length >= MAX_TEXT) "অনেক বড় ফাইল, প্রথম অংশ পড়া হয়েছে" else null))
            }
            AttachKind.PDF -> {
                val pages = PdfPages.renderJpegs(ctx, bytes, 8, 1100)
                if (pages.isEmpty()) AttachResult.Fail("\"$name\" খোলা যায়নি (পাসওয়ার্ড দেওয়া বা নষ্ট PDF হতে পারে)।")
                else AttachResult.Ok(Attached(name, kind, null, pages, "প্রথম ${pages.size}টি পাতা পড়া হবে"))
            }
            AttachKind.IMAGE -> {
                val jpeg = shrink(bytes)
                if (jpeg == null) AttachResult.Fail("\"$name\" ছবি হিসেবে খোলা যায়নি।") else AttachResult.Ok(Attached(name, kind, null, listOf(jpeg), null))
            }
        }
    }

    /** Photos are scaled down (long side 1600 px) so the request stays small and fast. */
    private fun shrink(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (maxOf(bounds.outWidth, bounds.outHeight) / sample > 2400) sample *= 2
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample }) ?: return null
        val scale = 1600f / maxOf(bmp.width, bmp.height)
        val out = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt().coerceAtLeast(1), (bmp.height * scale).toInt().coerceAtLeast(1), true) else bmp
        val bos = ByteArrayOutputStream()
        out.compress(Bitmap.CompressFormat.JPEG, 80, bos)
        return bos.toByteArray()
    }
}
