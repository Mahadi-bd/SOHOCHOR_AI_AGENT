package com.sahachor.app.docs

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import com.sahachor.app.i18n.Translator
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * A4 PDF built with Android's PdfDocument (system fonts handle Bengali shaping).
 * Modern design: dark title band with the logo, a small tag and the date; headings with an accent bar and a thin rule;
 * summary cards and bar comparisons; tables with a dark header row, zebra rows and a highlighted total row;
 * a footer with the page number out of the total (the document is laid out twice so the total is known).
 */
object PdfWriter {
    private const val W = 595
    private const val H = 842
    private const val M = 44

    fun write(spec: DocSpec, out: OutputStream, logoImage: Logo? = null) {
        val logo: Bitmap? = if (spec.branded) logoImage?.let { BitmapFactory.decodeByteArray(it.png, 0, it.png.size) } else null
        try {
            val pages = render(spec, logo, null, 0)
            val doc = PdfDocument()
            try { render(spec, logo, doc, pages); doc.writeTo(out) } finally { doc.close() }
        } finally { logo?.recycle() }
    }

    private fun darken(color: Int, by: Float): Int = Color.rgb((Color.red(color) * (1 - by)).toInt(), (Color.green(color) * (1 - by)).toInt(), (Color.blue(color) * (1 - by)).toInt())

    /** Lays the whole document out. With doc == null nothing is kept (it only counts the pages); returns the number of pages. */
    private fun render(spec: DocSpec, logo: Bitmap?, doc: PdfDocument?, total: Int): Int {
        val pal = Palette.of(spec.theme)
        val primary = Color.parseColor("#" + pal.primary)
        val light = Color.parseColor("#" + pal.light)
        val dark = darken(primary, 0.55f)
        val ink = Color.parseColor("#1F2937")
        val gray = Color.parseColor("#6B7280")
        val rule = Color.parseColor("#E5E7EB")
        val soft = Color.parseColor("#F8FAFC")
        val accents = listOf(primary, Color.parseColor("#059669"), Color.parseColor("#F59E0B"), Color.parseColor("#DC2626"), Color.parseColor("#7C3AED"), Color.parseColor("#0891B2"))
        val contentW = W - 2 * M
        val scratch: Bitmap? = if (doc == null) Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888) else null

        var pageNo = 1
        var page: PdfDocument.Page? = doc?.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
        var cv: Canvas = page?.canvas ?: Canvas(scratch!!)
        var y = M.toFloat()
        val fill = Paint(Paint.ANTI_ALIAS_FLAG)

        fun footer() {
            fill.color = rule
            cv.drawRect(M.toFloat(), (H - 38).toFloat(), (W - M).toFloat(), (H - 37).toFloat(), fill)
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = gray }
            val left = TextUtils.ellipsize(spec.title + "  •  " + (if (spec.branded) Branding.NAME else "সহচর"), tp, contentW * 0.7f, TextUtils.TruncateAt.END).toString()
            cv.drawText(left, M.toFloat(), (H - 22).toFloat(), tp)
            val label = Translator.tr("পৃষ্ঠা $pageNo / $total")
            cv.drawText(label, W - M - tp.measureText(label), (H - 22).toFloat(), tp)
        }

        fun newPage() {
            footer()
            page?.let { doc?.finishPage(it) }
            pageNo++
            page = doc?.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            cv = page?.canvas ?: Canvas(scratch!!)
            fill.color = dark
            cv.drawRect(0f, 0f, W.toFloat(), 5f, fill)
            y = M.toFloat()
        }

        fun layoutOf(text: String, size: Float, bold: Boolean, color: Int, width: Int, mult: Float, align: String = "left", underline: Boolean = false, italic: Boolean = false): StaticLayout {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                textSize = size; this.color = color
                typeface = if (italic) Typeface.create(Typeface.DEFAULT, Typeface.ITALIC) else if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
                isUnderlineText = underline
            }
            val b = StaticLayout.Builder.obtain(text, 0, text.length, tp, width.coerceAtLeast(1)).setLineSpacing(0f, mult)
            when (align) {
                "center" -> b.setAlignment(Layout.Alignment.ALIGN_CENTER)
                "right" -> b.setAlignment(Layout.Alignment.ALIGN_OPPOSITE)
                "justify" -> b.setJustificationMode(Layout.JUSTIFICATION_MODE_INTER_WORD)
            }
            return b.build()
        }

        fun oneLine(text: String, size: Float, bold: Boolean, color: Int, width: Float): String {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
            return TextUtils.ellipsize(text, tp, width, TextUtils.TruncateAt.END).toString()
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
                if (bar != 0) {
                    fill.color = bar
                    cv.drawRect(M + 4f, y, M + 7f, y + (bottom - top), fill)
                }
                if (dot && i == 0) {
                    fill.color = primary
                    cv.drawCircle(M + 4f, y + (bottom - top) / 2f, 2.8f, fill)
                }
                cv.save()
                cv.translate((M + indent).toFloat(), y - top)
                cv.clipRect(0f, top.toFloat(), width.toFloat(), bottom.toFloat())
                layout.draw(cv)
                cv.restore()
                y += (bottom - top)
            }
            y += after
        }

        fun heading(text: String, align: String = "left") {
            val centered = align == "center" || align == "right"
            val layout = layoutOf(text, 15.5f, true, dark, if (centered) contentW else contentW - 14, 1.2f, align)
            val h = layout.height.toFloat()
            if (y + 16 + h + 44 > H - M) newPage()
            y += 16
            if (!centered) {
                fill.color = primary
                cv.drawRoundRect(RectF(M.toFloat(), y, M + 4.5f, y + h), 2f, 2f, fill)
            }
            cv.save(); cv.translate(if (centered) M.toFloat() else M + 14f, y); layout.draw(cv); cv.restore()
            y += h + 4
            fill.color = rule
            cv.drawRect(M.toFloat(), y, (M + contentW).toFloat(), y + 1f, fill)
            y += 9
        }

        /** Highlighted box (key facts, warnings): tinted background with a coloured bar. */
        fun callout(text: String, align: String) {
            val pad = 11
            val layout = layoutOf(text, 11.5f, false, ink, contentW - 2 * pad - 6, 1.3f, align)
            val h = layout.height + 2f * pad
            if (h > H - 2 * M) { draw(text, 11.5f, false, ink, 0, 0f, 6f, align = align); return }
            if (y + h + 12 > H - M - 14) newPage()
            y += 4f
            fill.color = light
            cv.drawRoundRect(RectF(M.toFloat(), y, (M + contentW).toFloat(), y + h), 9f, 9f, fill)
            fill.color = primary
            cv.drawRoundRect(RectF(M.toFloat(), y, M + 5f, y + h), 2.5f, 2.5f, fill)
            cv.save(); cv.translate((M + 8 + pad).toFloat(), y + pad); layout.draw(cv); cv.restore()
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
            val last = rows.size - 1
            fun isTotal(i: Int) = i == last && i > 1 && rows[i].firstOrNull()?.trim()?.let { it.startsWith("মোট") || it.startsWith("সর্বমোট") || it.startsWith("Total", ignoreCase = true) } == true
            fun drawRow(r: List<String>, head: Boolean, zebra: Boolean, total: Boolean, repeatHeader: Boolean) {
                val ls = (0 until n).map { j -> layoutOf(r.getOrElse(j) { "" }, 10f, head || total, if (head) Color.WHITE else ink, cw - 2 * pad, 1.2f) }
                val h = (ls.maxOf { it.height } + 2 * pad).toFloat()
                if (y + h > H - M - 14) {
                    newPage()
                    if (!head && repeatHeader) drawRow(rows[0], true, false, false, false)
                }
                fill.color = if (head) dark else if (total) light else if (zebra) soft else Color.WHITE
                cv.drawRect(M.toFloat(), y, (M + contentW).toFloat(), y + h, fill)
                fill.color = if (head) dark else rule
                cv.drawRect(M.toFloat(), y + h - 1f, (M + contentW).toFloat(), y + h, fill)
                if (!head) { fill.color = rule; cv.drawRect(M.toFloat(), y, M + 1f, y + h, fill); cv.drawRect(M + contentW - 1f, y, (M + contentW).toFloat(), y + h, fill) }
                ls.forEachIndexed { j, l ->
                    cv.save(); cv.translate((M + j * cw + pad).toFloat(), y + pad); l.draw(cv); cv.restore()
                }
                y += h
            }
            rows.forEachIndexed { i, r -> drawRow(r, i == 0, i % 2 == 0 && i > 0, isTotal(i), true) }
            y += 12
        }

        fun stats(items: List<Stat>) {
            items.chunked(4).forEach { row ->
                val gap = 10f
                val w = (contentW - gap * (row.size - 1)) / row.size
                val h = 66f
                if (y + h + 12 > H - M - 14) newPage()
                row.forEachIndexed { i, st ->
                    val x = M + i * (w + gap)
                    val accent = accents[i % accents.size]
                    fill.color = soft
                    cv.drawRoundRect(RectF(x, y, x + w, y + h), 9f, 9f, fill)
                    fill.color = rule
                    cv.drawRect(x + 9f, y + h - 0.8f, x + w - 9f, y + h, fill)
                    fill.color = accent
                    cv.drawRoundRect(RectF(x + 8f, y, x + w - 8f, y + 3.5f), 2f, 2f, fill)
                    cv.save(); cv.translate(x + 9f, y + 9f); layoutOf(oneLine(st.label, 8f, false, gray, w - 18f), 8f, false, gray, (w - 18f).toInt(), 1.1f).draw(cv); cv.restore()
                    val vs = if (st.value.length > 11) 12.5f else 16f
                    cv.save(); cv.translate(x + 9f, y + 25f); layoutOf(oneLine(st.value, vs, true, accent, w - 18f), vs, true, accent, (w - 18f).toInt(), 1.1f).draw(cv); cv.restore()
                    if (st.note.isNotBlank()) { cv.save(); cv.translate(x + 9f, y + 49f); layoutOf(oneLine(st.note, 7.5f, false, gray, w - 18f), 7.5f, false, gray, (w - 18f).toInt(), 1.1f).draw(cv); cv.restore() }
                }
                y += h + 10
            }
        }

        fun bars(items: List<BarItem>) {
            val top = items.maxOf { it.value }.coerceAtLeast(1.0)
            val labelW = 128f
            val valueW = 74f
            val trackX = M + labelW + 4f
            val trackW = contentW - labelW - valueW - 8f
            items.forEachIndexed { i, it ->
                if (y + 24f > H - M - 14) newPage()
                cv.save(); cv.translate(M.toFloat(), y + 2f); layoutOf(oneLine(it.label, 9.5f, true, ink, labelW - 4f), 9.5f, true, ink, labelW.toInt(), 1.1f).draw(cv); cv.restore()
                fill.color = Color.parseColor("#E2E8F0")
                cv.drawRoundRect(RectF(trackX, y + 4f, trackX + trackW, y + 13f), 4.5f, 4.5f, fill)
                fill.color = accents[i % accents.size]
                cv.drawRoundRect(RectF(trackX, y + 4f, trackX + maxOf(7f, (trackW * (it.value / top)).toFloat()), y + 13f), 4.5f, 4.5f, fill)
                cv.save(); cv.translate(trackX + trackW + 6f, y + 2f); layoutOf(oneLine(it.display, 9.5f, true, ink, valueW - 4f), 9.5f, true, ink, valueW.toInt(), 1.1f, "right").draw(cv); cv.restore()
                y += 24f
            }
            y += 8f
        }

        // ---- Title band: dark, with the logo, a small tag and the date ----
        val hasTop = spec.branded || spec.tag.isNotBlank()
        val titleW = contentW - 140
        val titleLayout = layoutOf(spec.title, 22f, true, Color.WHITE, titleW, 1.18f)
        val subLayout = if (spec.subtitle.isNotBlank()) layoutOf(spec.subtitle, 9.5f, false, Color.parseColor("#C7D5E5"), titleW, 1.25f) else null
        val topPad = if (hasTop) 66f else 30f
        val bandH = maxOf(118f, topPad + titleLayout.height.toFloat() + (subLayout?.height?.toFloat() ?: 0f) + 28f)
        fill.color = dark
        cv.drawRect(0f, 0f, W.toFloat(), bandH, fill)
        fill.color = primary
        cv.drawRect(0f, bandH, W.toFloat(), bandH + 3.5f, fill)
        var x = M.toFloat()
        if (spec.branded) {
            if (logo != null && logo.width > 0 && logo.height > 0) {
                fill.color = Color.WHITE
                cv.drawRoundRect(RectF(x, 16f, x + 46f, 62f), 10f, 10f, fill)
                val box = 38f
                val sc = minOf(box / logo.width, box / logo.height)
                val lw = logo.width * sc
                val lh = logo.height * sc
                cv.drawBitmap(logo, null, RectF(x + (46f - lw) / 2f, 39f - lh / 2f, x + (46f + lw) / 2f, 39f + lh / 2f), Paint(Paint.FILTER_BITMAP_FLAG))
                x += 56f
            }
            val brand = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 14f; color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; letterSpacing = 0.16f }
            cv.drawText(Branding.NAME, x, 44f, brand)
            x += brand.measureText(Branding.NAME) + 12f
        }
        if (spec.tag.isNotBlank()) {
            val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 8.5f; color = Color.parseColor("#BFD7FF"); typeface = Typeface.DEFAULT_BOLD }
            val tw = tp.measureText(spec.tag) + 18f
            fill.color = Color.parseColor("#33FFFFFF")
            cv.drawRoundRect(RectF(x, 29f, x + tw, 47f), 9f, 9f, fill)
            cv.drawText(spec.tag, x + 9f, 41.5f, tp)
        }
        val bx = (W - M - 124).toFloat()
        fill.color = Color.parseColor("#26FFFFFF")
        cv.drawRoundRect(RectF(bx, 16f, bx + 124f, 56f), 9f, 9f, fill)
        val small = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 7.5f; color = Color.parseColor("#C7D5E5") }
        val dateP = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10.5f; color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD }
        val dateText = Translator.tr(SimpleDateFormat("d MMMM yyyy", Locale.getDefault()).format(Date()))
        cv.drawText(Translator.tr("তারিখ"), bx + 10f, 30f, small)
        cv.drawText(dateText, bx + 10f, 46f, dateP)
        cv.save(); cv.translate(M.toFloat(), topPad); titleLayout.draw(cv); cv.restore()
        subLayout?.let { cv.save(); cv.translate(M.toFloat(), topPad + titleLayout.height + 4f); it.draw(cv); cv.restore() }
        y = bandH + 26f

        for (b in spec.blocks) when (b) {
            is Block.Heading -> heading(b.text, DocLayout.resolvedAlign(b.align, "normal"))
            is Block.Para -> paragraph(b)
            is Block.Bullets -> b.items.forEach { draw(it, 11.5f, false, ink, 16, 0f, 4f, dot = true) }
            is Block.Table -> table(b.rows)
            is Block.Stats -> stats(b.items)
            is Block.Bars -> bars(b.items)
        }
        footer()
        page?.let { doc?.finishPage(it) }
        scratch?.recycle()
        return pageNo
    }
}
