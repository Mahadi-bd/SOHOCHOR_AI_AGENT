package com.sahachor.app.docs

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.OutputStream

/**
 * A4 PDF built with Android's PdfDocument (system fonts handle Bengali shaping).
 * Design: coloured title band, coloured headings with an accent bar, coloured bullets, zebra tables with a repeating header row, page footer with numbers.
 */
object PdfWriter {
    private const val W = 595
    private const val H = 842
    private const val M = 48

    fun write(spec: DocSpec, out: OutputStream, logoImage: Logo? = null) {
        val logo: Bitmap? = if (spec.branded) logoImage?.let { BitmapFactory.decodeByteArray(it.png, 0, it.png.size) } else null
        val pal = Palette.of(spec.theme)
        val primary = Color.parseColor("#" + pal.primary)
        val light = Color.parseColor("#" + pal.light)
        val ink = Color.parseColor("#1F2937")
        val gray = Color.parseColor("#6B7280")
        val rule = Color.parseColor("#E5E7EB")
        val contentW = W - 2 * M

        val doc = PdfDocument()
        var pageNo = 1
        var page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        var y = M.toFloat()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        fun footer() {
            val c = page.canvas
            fill.color = rule
            c.drawRect(M.toFloat(), (H - 38).toFloat(), (W - M).toFloat(), (H - 37).toFloat(), fill)
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 9f; color = gray }
            c.drawText(if (spec.branded) Branding.NAME else "সহচর", M.toFloat(), (H - 22).toFloat(), tp)
            val label = pageNo.toString()
            c.drawText(label, W - M - tp.measureText(label), (H - 22).toFloat(), tp)
        }

        fun newPage() {
            footer()
            doc.finishPage(page)
            pageNo++
            page = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            y = M.toFloat()
        }

        fun layoutOf(text: String, size: Float, bold: Boolean, color: Int, width: Int, mult: Float, align: String = "left", underline: Boolean = false, italic: Boolean = false): StaticLayout {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size; this.color = color
                typeface = if (italic) Typeface.create(Typeface.DEFAULT, Typeface.ITALIC) else if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isUnderlineText = underline
            }
            val b = StaticLayout.Builder.obtain(text, 0, text.length, tp, width).setLineSpacing(0f, mult)
            when (align) {
                "center" -> b.setAlignment(Layout.Alignment.ALIGN_CENTER)
                "right" -> b.setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                "justify" -> b.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
            }
            return b.build()
        }

        /** Draws text line by line so a long paragraph flows across pages. */
        fun draw(text: String, size: Float, bold: Boolean, color: Int, indent: Int, before: Float, after: Float, dot: Boolean = false, align: String = "left", underline: Boolean = false, italic: Boolean = false, bar: Int = 0) {
            if (text.isBlank()) return
            val width = contentW - indent
            val layout = layoutOf(text, size, bold, color, width, 1.3f, align, underline, italic)
            y += before
            for (i in 0 until layout.lineCount) {
                val top = layout.getLineTop(i)
                val bottom = layout.getLineBottom(i)
                if (y + (bottom - top) > H - M - 14) newPage()
                val c = page.canvas
                if (bar != 0) {
                    fill.color = bar
                    c.drawRect(M + 4f, y, M + 7f, y + (bottom - top), fill)
                }
                if (dot && i == 0) {
                    fill.color = primary
                    c.drawCircle(M + 4f, y + (bottom - top) / 2f, 2.8f, fill)
                }
                c.save()
                c.translate((M + indent).toFloat(), y - top)
                c.clipRect(0f, top.toFloat(), width.toFloat(), bottom.toFloat())
                layout.draw(c)
                c.restore()
                y += (bottom - top)
            }
            y += after
        }

        fun heading(text: String, align: String = "left") {
            val centered = align == "center" || align == "right"
            val layout = layoutOf(text, 16f, true, primary, if (centered) contentW else contentW - 12, 1.2f, align)
            val h = layout.height.toFloat()
            if (y + 14 + h + 40 > H - M) newPage()
            y += 14
            val c = page.canvas
            if (!centered) {
                fill.color = primary
                c.drawRect(M.toFloat(), y, M + 4f, y + h, fill)
            }
            c.save(); c.translate(if (centered) M.toFloat() else M + 12f, y); layout.draw(c); c.restore()
            y += h + 6
        }

        /** Highlighted box (key facts, warnings): tinted background with a coloured bar. */
        fun callout(text: String, align: String) {
            val pad = 10
            val layout = layoutOf(text, 11.5f, false, ink, contentW - 2 * pad - 6, 1.3f, align)
            val h = layout.height + 2f * pad
            if (h > H - 2 * M) { draw(text, 11.5f, false, ink, 0, 0f, 6f, align = align); return }
            if (y + h + 12 > H - M - 14) newPage()
            y += 4f
            val c = page.canvas
            fill.color = light
            c.drawRoundRect(RectF(M.toFloat(), y, (M + contentW).toFloat(), y + h), 8f, 8f, fill)
            fill.color = primary
            c.drawRect(M.toFloat(), y, M + 4f, y + h, fill)
            c.save(); c.translate((M + 6 + pad).toFloat(), y + pad); layout.draw(c); c.restore()
            y += h + 10
        }

        fun paragraph(p: Block.Para) {
            val a = DocLayout.resolvedAlign(p.align, p.style)
            when (p.style) {
                "bold" -> draw(p.text, 11.5f, true, ink, 0, 0f, 6f, align = a)
                "subject" -> draw(p.text, 12.5f, true, ink, 0, 8f, 10f, align = a, underline = true)
                "signature" -> draw(p.text, 11.5f, true, ink, 0, 22f, 2f, align = a)
                "quote" -> draw(p.text, 11.5f, false, gray, 18, 2f, 8f, align = a, italic = true, bar = Color.parseColor("#CBD5E1"))
                "callout" -> callout(p.text, a)
                else -> draw(p.text, 11.5f, false, ink, 0, 0f, 6f, align = a)
            }
        }

        fun table(rows: List<List<String>>) {
            val n = rows.maxOf { it.size }.coerceAtLeast(1)
            val cw = contentW / n
            val pad = 6
            fun drawRow(r: List<String>, head: Boolean, zebra: Boolean, repeatHeader: Boolean) {
                val ls = (0 until n).map { j -> layoutOf(r.getOrElse(j) { "" }, 10.5f, head, if (head) Color.WHITE else ink, cw - 2 * pad, 1.2f) }
                val h = (ls.maxOf { it.height } + 2 * pad).toFloat()
                if (y + h > H - M - 14) {
                    newPage()
                    if (!head && repeatHeader) drawRow(rows[0], true, false, false)
                }
                val c = page.canvas
                fill.color = if (head) primary else if (zebra) light else Color.WHITE
                c.drawRect(M.toFloat(), y, (M + contentW).toFloat(), y + h, fill)
                fill.color = Color.parseColor("#D1D5DB")
                c.drawRect(M.toFloat(), y + h - 1f, (M + contentW).toFloat(), y + h, fill)
                ls.forEachIndexed { j, l ->
                    c.save(); c.translate((M + j * cw + pad).toFloat(), y + pad); l.draw(c); c.restore()
                }
                y += h
            }
            rows.forEachIndexed { i, r -> drawRow(r, i == 0, i % 2 == 0 && i > 0, true) }
            y += 10
        }

        // Branding strip: logo + name on a white header, then the coloured title band
        var headerH = 0f
        if (spec.branded) {
            headerH = 66f
            val c = page.canvas
            var textX = M.toFloat()
            if (logo != null && logo.width > 0 && logo.height > 0) {
                val lh = 44f
                val lw = lh * logo.width / logo.height
                c.drawBitmap(logo, null, RectF(M.toFloat(), 11f, M + lw, 11f + lh), Paint(Paint.FILTER_BITMAP_FLAG))
                textX = M + lw + 10f
            }
            val brand = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = 17f; color = primary; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.14f
            }
            c.drawText(Branding.NAME, textX, 11f + 22f + 6f, brand)
        }
        val titleLayout = layoutOf(spec.title, 24f, true, Color.WHITE, contentW, 1.2f)
        val bandH = maxOf(96f, titleLayout.height + 56f)
        fill.color = primary
        page.canvas.drawRect(0f, headerH, W.toFloat(), headerH + bandH, fill)
        page.canvas.save(); page.canvas.translate(M.toFloat(), headerH + (bandH - titleLayout.height) / 2f); titleLayout.draw(page.canvas); page.canvas.restore()
        y = headerH + bandH + 22f

        for (b in spec.blocks) when (b) {
            is Block.Heading -> heading(b.text, DocLayout.resolvedAlign(b.align, "normal"))
            is Block.Para -> paragraph(b)
            is Block.Bullets -> b.items.forEach { draw(it, 11.5f, false, ink, 16, 0f, 4f, dot = true) }
            is Block.Table -> table(b.rows)
        }
        footer()
        doc.finishPage(page)
        try { doc.writeTo(out) } finally { doc.close(); logo?.recycle() }
    }
}
