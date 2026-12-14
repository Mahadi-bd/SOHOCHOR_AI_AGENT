package com.sahachor.app.finance

import android.content.Context
import android.graphics.Bitmap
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
import com.sahachor.app.data.Book
import com.sahachor.app.docs.DocumentStore
import com.sahachor.app.docs.Sheet
import com.sahachor.app.docs.SheetSpec
import com.sahachor.app.docs.SpecParser
import com.sahachor.app.docs.XlsxWriter
import com.sahachor.app.i18n.Translator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private fun t(s: String) = Translator.tr(s)

private fun money(minor: Long): String = t((if (minor < 0) "-" else "") + Money.format(kotlin.math.abs(minor)))

private fun plain(minor: Long): String = t(Money.format(kotlin.math.abs(minor)).removePrefix("৳").let { (if (minor < 0) "-৳" else "৳") + it }.removePrefix("৳"))

/** Builds the professional accounts report (PDF and Excel) from the real entries of a book. */
object FinanceReports {
    suspend fun generate(ctx: Context, store: DocumentStore, book: Book, st: Statement, periodLabel: String, owner: String, formats: Set<String>, periodEnd: Long): List<String> =
        withContext(Dispatchers.IO) {
            val base = SpecParser.fileBase("${book.name} হিসাব $periodLabel")
            val cal = Calendar.getInstance(Locale.ROOT).apply { timeInMillis = periodEnd - 1 }
            val days = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
            val out = mutableListOf<String>()
            if ("pdf" in formats) out += store.write("pdf", base) { FinancePdf(book, st, periodLabel, owner, days).write(it) }.name
            if ("xlsx" in formats) out += store.write("xlsx", base) { it.write(XlsxWriter.build(spreadsheet(book, st, periodLabel))) }.name
            out
        }

    private fun spreadsheet(book: Book, st: Statement, label: String): SheetSpec {
        fun n(v: Long) = String.format(Locale.US, "%.2f", v / 100.0)
        val day = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val summary = listOf(
            listOf(t("বিষয়"), t("পরিমাণ (৳)")),
            listOf(t("খাতা"), book.name), listOf(t("সময়কাল"), label),
            listOf(t("প্রারম্ভিক নগদ"), n(st.openingCash)), listOf(t("মোট আয়"), n(st.income)), listOf(t("মোট ব্যয়"), n(st.expense)),
            listOf(t("মুনাফা / (ক্ষতি)"), n(st.profit)), listOf(t("নগদ আসা"), n(st.cashIn)), listOf(t("নগদ যাওয়া"), n(st.cashOut)),
            listOf(t("শেষ নগদ স্থিতি"), n(st.closingCash)), listOf(t("মোট পাওনা"), n(st.totalReceivable)), listOf(t("মোট দেনা"), n(st.totalPayable)),
            listOf(t("নিট পাওনা"), n(st.netDue)),
        )
        val ledger = mutableListOf(listOf(t("তারিখ"), t("বিবরণ"), t("খাত"), t("ধরন"), t("ব্যক্তি / প্রতিষ্ঠান"), t("পরিমাণ (৳)"), t("নগদ স্থিতি (৳)")))
        ledger += listOf("", t("আগের নগদ জের"), "", "", "", "", n(st.openingCash))
        st.rows.forEach { r -> ledger += listOf(day.format(Date(r.txn.ts)), r.txn.note.ifBlank { r.txn.category }, r.txn.category, t(Kinds.label(r.txn.kind)), r.txn.party, n(r.txn.amountMinor), n(r.balance)) }
        val cats = mutableListOf(listOf(t("খাত"), t("ধরন"), t("পরিমাণ (৳)"), t("শতাংশ")))
        st.expenseByCategory.forEach { cats += listOf(it.first, t("খরচ"), n(it.second), String.format(Locale.US, "%.1f", Ledger.percent(it.second, st.expense))) }
        st.incomeByCategory.forEach { cats += listOf(it.first, t("আয়"), n(it.second), String.format(Locale.US, "%.1f", Ledger.percent(it.second, st.income))) }
        val dues = mutableListOf(listOf(t("ধরন"), t("ব্যক্তি / প্রতিষ্ঠান"), t("বিবরণ"), t("শেষ তারিখ"), t("বকেয়া (৳)"), t("অবস্থা")))
        st.receivables.forEach { dues += listOf(t("পাওনা"), it.party, it.lastNote, day.format(Date(it.lastTs)), n(it.outstanding), t(if (it.outstanding > 0) "বকেয়া" else "পরিশোধিত")) }
        st.payables.forEach { dues += listOf(t("দেনা"), it.party, it.lastNote, day.format(Date(it.lastTs)), n(it.outstanding), t(if (it.outstanding > 0) "বকেয়া" else "পরিশোধিত")) }
        return SheetSpec("${book.name} · $label", listOf(Sheet(t("সারাংশ"), summary), Sheet(t("দৈনিক খতিয়ান"), ledger), Sheet(t("খাত অনুযায়ী"), cats), Sheet(t("দেনা-পাওনা"), dues)))
    }
}

private class FinancePdf(private val book: Book, private val st: Statement, private val label: String, private val owner: String, private val days: Int) {
    private val W = 595
    private val H = 842
    private val M = 30
    private val cw = W - 2 * M
    private val navy = Color.parseColor("#0F2A43")
    private val blue = Color.parseColor("#1E88E5")
    private val ink = Color.parseColor("#1F2937")
    private val muted = Color.parseColor("#6B7280")
    private val green = Color.parseColor("#059669")
    private val red = Color.parseColor("#DC2626")
    private val orange = Color.parseColor("#F59E0B")
    private val border = Color.parseColor("#E5E7EB")
    private val page = Color.parseColor("#F3F6FA")
    private val palette = listOf("#0284C7", "#10B981", "#F59E0B", "#EF4444", "#8B5CF6", "#06B6D4", "#64748B").map { Color.parseColor(it) }

    fun write(out: OutputStream) {
        val counter = Renderer(null, 0)
        counter.render()
        val doc = PdfDocument()
        Renderer(doc, counter.pages).render()
        doc.writeTo(out)
        doc.close()
    }

    private inner class Renderer(private val doc: PdfDocument?, private val total: Int) {
        var pages = 0
        private var current: PdfDocument.Page? = null
        private var c: Canvas = Canvas()
        private var y = 0f
        private val scratch: Bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
        private val fillP = Paint(Paint.ANTI_ALIAS_FLAG)
        private val lineP = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 0.8f }

        private fun begin() {
            finish()
            pages++
            if (doc != null) { val p = doc.startPage(PdfDocument.PageInfo.Builder(W, H, pages).create()); current = p; c = p.canvas } else c = Canvas(scratch)
            fillP.color = page
            c.drawRect(0f, 0f, W.toFloat(), H.toFloat(), fillP)
            y = M.toFloat()
        }

        private fun finish() {
            if (pages == 0) return
            footer()
            current?.let { doc?.finishPage(it) }
            current = null
        }

        private fun ensure(h: Float) { if (y + h > H - 46) begin() }

        private fun layout(text: String, size: Float, bold: Boolean, color: Int, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, maxLines: Int = Int.MAX_VALUE): StaticLayout {
            val p = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { textSize = size; this.color = color; typeface = if (bold) Typeface.DEFAULT_BOLD else Typeface.DEFAULT }
            val b = StaticLayout.Builder.obtain(text, 0, text.length, p, width.coerceAtLeast(1)).setAlignment(align).setLineSpacing(0f, 1.12f)
            if (maxLines != Int.MAX_VALUE) b.setMaxLines(maxLines).setEllipsize(TextUtils.TruncateAt.END)
            return b.build()
        }

        /** Draws text at (x, top) and returns its height. */
        private fun draw(text: String, x: Float, top: Float, size: Float, bold: Boolean, color: Int, width: Int, align: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL, maxLines: Int = Int.MAX_VALUE): Float {
            val l = layout(text, size, bold, color, width, align, maxLines)
            c.save(); c.translate(x, top); l.draw(c); c.restore()
            return l.height.toFloat()
        }

        private fun box(x: Float, top: Float, w: Float, h: Float, fill: Int, stroke: Int? = null, r: Float = 7f) {
            fillP.color = fill
            c.drawRoundRect(RectF(x, top, x + w, top + h), r, r, fillP)
            if (stroke != null) { lineP.color = stroke; c.drawRoundRect(RectF(x, top, x + w, top + h), r, r, lineP) }
        }

        private fun chip(text: String, x: Float, top: Float, w: Float, color: Int) {
            box(x, top, w, 13f, (color and 0x00FFFFFF) or 0x26000000, null, 6.5f)
            draw(text, x, top + 2f, 7f, true, color, w.toInt(), Layout.Alignment.ALIGN_CENTER, 1)
        }

        fun render() { renderAll() }

        private fun footer() {
            lineP.color = border
            c.drawLine(M.toFloat(), (H - 34).toFloat(), (W - M).toFloat(), (H - 34).toFloat(), lineP)
            draw(t("${book.name} • স্বয়ংক্রিয় হিসাব রিপোর্ট"), M.toFloat(), (H - 28).toFloat(), 8f, false, muted, 360, maxLines = 1)
            draw(t("পৃষ্ঠা $pages / $total"), (W - M - 90).toFloat(), (H - 28).toFloat(), 8f, false, muted, 90, Layout.Alignment.ALIGN_OPPOSITE, 1)
        }

        private fun header() {
            fillP.color = navy
            c.drawRect(0f, 0f, W.toFloat(), 118f, fillP)
            fillP.color = blue
            c.drawRect(0f, 118f, W.toFloat(), 121f, fillP)
            val tag = t(if (book.kind == "shop") "ব্যবসায়িক হিসাব খাতা (ক্যাশ বুক ও লেজার)" else "পার্সোনাল ফাইন্যান্স ও ক্যাশ-ফ্লো লেজার")
            val tagL = layout(tag, 8f, true, Color.parseColor("#9CC9FF"), 300, maxLines = 1)
            box(M.toFloat(), 16f, minOf(tagL.getLineWidth(0) + 18f, 320f), 17f, Color.parseColor("#2A4F7A"), Color.parseColor("#3B82F6"), 8.5f)
            draw(tag, M + 9f, 19f, 8f, true, Color.parseColor("#9CC9FF"), 300, maxLines = 1)
            val h1 = draw(t("মাসিক আয়-ব্যয় ও দেনা-পাওনার বিস্তারিত বিবরণী"), M.toFloat(), 40f, 19f, true, Color.WHITE, 335)
            val sub = if (owner.isNotBlank()) t("হিসাবধারী: $owner") + " • " + book.name else t("খাতা: ${book.name}")
            draw(sub, M.toFloat(), 40f + h1 + 4f, 8.5f, false, Color.parseColor("#B6C7D9"), 335)
            val bx = (W - M - 172).toFloat()
            box(bx, 18f, 172f, 84f, Color.parseColor("#1B3A57"), Color.parseColor("#33FFFFFF"))
            draw(t("হিসাবকাল (মাস)"), bx + 10f, 26f, 8f, false, Color.parseColor("#9FB3C8"), 152, Layout.Alignment.ALIGN_OPPOSITE)
            draw(t("$label ($days দিন)"), bx + 10f, 40f, 12f, true, Color.parseColor("#38BDF8"), 152, Layout.Alignment.ALIGN_OPPOSITE, 2)
            draw(t("প্রারম্ভিক জের: ${money(st.openingCash)}"), bx + 10f, 80f, 8.5f, false, Color.WHITE, 152, Layout.Alignment.ALIGN_OPPOSITE, 1)
            y = 138f
        }

        private fun section(title: String, sub: String) {
            ensure(44f)
            fillP.color = blue
            c.drawRect(M.toFloat(), y, M + 3f, y + 28f, fillP)
            draw(t(title), M + 10f, y, 12.5f, true, ink, cw - 10, maxLines = 1)
            draw(t(sub), M + 10f, y + 16f, 8f, false, muted, cw - 10, maxLines = 1)
            y += 40f
        }

        private fun kpis() {
            ensure(92f)
            val w = (cw - 30) / 4f
            val profit = st.profit
            val cards = listOf(
                Triple(t("মোট আয় (বিক্রয়সহ)"), money(st.income), green) to (t(if (profit >= 0) "মুনাফা: ${money(profit)}" else "ক্ষতি: ${money(-profit)}") to green),
                Triple(t("মোট ব্যয়"), money(st.expense), red) to (t("আয়ের ${"%.1f".format(Locale.US, Ledger.percent(st.expense, st.income))}% ব্যয়িত") to red),
                Triple(t("মাস শেষে নগদ স্থিতি"), money(st.closingCash), blue) to (t("নিট পরিবর্তন: ${money(st.closingCash - st.openingCash)}") to blue),
                Triple(t("নিট পাওনা অবস্থান"), money(st.netDue), orange) to (t("পাবো ${money(st.totalReceivable)} | দেবো ${money(st.totalPayable)}") to orange),
            )
            cards.forEachIndexed { i, (main, badge) ->
                val x = M + i * (w + 10f)
                box(x, y, w, 80f, Color.WHITE, border)
                fillP.color = main.third
                c.drawRect(x + 6f, y, x + w - 6f, y + 3f, fillP)
                draw(main.first, x + 8f, y + 9f, 7.5f, false, muted, (w - 16).toInt(), maxLines = 2)
                draw(main.second, x + 8f, y + 30f, if (main.second.length > 11) 12.5f else 15f, true, main.third, (w - 16).toInt(), maxLines = 1)
                box(x + 8f, y + 56f, w - 16f, 16f, (badge.second and 0x00FFFFFF) or 0x22000000, null, 5f)
                draw(badge.first, x + 10f, y + 59f, 6.8f, true, ink, (w - 20).toInt(), maxLines = 1)
            }
            y += 92f
        }

        private fun categoriesAndChart() {
            val rows = st.expenseByCategory.take(7)
            val sources = st.incomeByCategory.take(5)
            val leftH = 30f + rows.size * 24f + 12f
            val rightH = 30f + sources.size * 18f + 24f + 132f
            val h = maxOf(leftH, rightH, 120f)
            ensure(h + 8f)
            val lw = 292f
            val rx = M + lw + 10f
            val rw = cw - lw - 10f
            box(M.toFloat(), y, lw, h, Color.WHITE, border)
            draw(t("খাতভিত্তিক ব্যয়ের বিভাজন (মোট: ${money(st.expense)})"), M + 10f, y + 8f, 8.8f, true, ink, (lw - 20).toInt(), maxLines = 1)
            if (rows.isEmpty()) draw(t("এই সময়ে কোনো ব্যয় নেই"), M + 10f, y + 30f, 8f, false, muted, (lw - 20).toInt())
            rows.forEachIndexed { i, (name, v) ->
                val ry = y + 30f + i * 24f
                draw(name, M + 10f, ry, 8f, true, ink, 100, maxLines = 1)
                val tx = M + 112f
                val tw = lw - 112f - 96f
                box(tx, ry + 3f, tw, 7f, Color.parseColor("#E2E8F0"), null, 3.5f)
                box(tx, ry + 3f, (tw * (v.toFloat() / st.expense.coerceAtLeast(1L))).coerceAtLeast(6f), 7f, palette[i % palette.size], null, 3.5f)
                draw(money(v), tx + tw + 4f, ry, 7.8f, true, ink, 56, Layout.Alignment.ALIGN_OPPOSITE, 1)
                draw(t("${"%.1f".format(Locale.US, Ledger.percent(v, st.expense))}%"), tx + tw + 60f, ry, 7f, false, muted, 32, Layout.Alignment.ALIGN_OPPOSITE, 1)
            }
            box(rx, y, rw, h, Color.WHITE, border)
            draw(t("আয়ের উৎসসমূহ ও সাপ্তাহিক ব্যয় প্রবণতা"), rx + 10f, y + 8f, 8.8f, true, ink, (rw - 20).toInt(), maxLines = 1)
            var sy = y + 28f
            sources.forEach { (name, v) ->
                draw(name, rx + 10f, sy, 8f, false, ink, (rw - 90).toInt(), maxLines = 1)
                draw(money(v), rx + rw - 84f, sy, 8f, true, green, 74, Layout.Alignment.ALIGN_OPPOSITE, 1)
                sy += 18f
            }
            lineP.color = border
            c.drawLine(rx + 10f, sy + 1f, rx + rw - 10f, sy + 1f, lineP)
            draw(t("মোট আয়"), rx + 10f, sy + 5f, 8.2f, true, ink, 90, maxLines = 1)
            draw(money(st.income), rx + rw - 84f, sy + 5f, 8.2f, true, green, 74, Layout.Alignment.ALIGN_OPPOSITE, 1)
            weekly(rx + 8f, sy + 26f, rw - 16f, 100f)
            y += h + 12f
        }

        private fun weekly(x: Float, top: Float, w: Float, h: Float) {
            val v = Ledger.weeklyExpense(st.rows).let { if (it[4] == 0L) it.take(4) else it }
            draw(t("সাপ্তাহিক ব্যয়ের তুলনামূলক চিত্র (টাকায়)"), x, top - 2f, 7.3f, true, muted, w.toInt(), maxLines = 1)
            val base = top + h - 12f
            lineP.color = border
            c.drawLine(x, base, x + w, base, lineP)
            val mx = (v.maxOrNull() ?: 1L).coerceAtLeast(1L)
            val bw = w / (v.size * 1.6f)
            v.forEachIndexed { i, a ->
                val bx = x + (i + 0.3f) * (w / v.size)
                val bh = ((h - 40f) * a.toFloat() / mx).coerceAtLeast(if (a > 0) 3f else 0f)
                box(bx, base - bh, bw, bh, palette[i % palette.size], null, 2.5f)
                draw(plain(a), bx - 8f, base - bh - 10f, 6.3f, true, ink, (bw + 16).toInt(), Layout.Alignment.ALIGN_CENTER, 1)
                draw(t("সপ্তাহ ${i + 1}"), bx - 8f, base + 2f, 6.3f, false, muted, (bw + 16).toInt(), Layout.Alignment.ALIGN_CENTER, 1)
            }
        }

        private fun duesTables() {
            val rec = st.receivables.take(8)
            val pay = st.payables.take(8)
            if (rec.isEmpty() && pay.isEmpty()) {
                ensure(24f)
                draw(t("কোনো দেনা-পাওনা নেই"), M.toFloat(), y, 9f, false, muted, cw)
                y += 24f
                return
            }
            val rows = maxOf(rec.size, pay.size).coerceAtLeast(1)
            val h = 20f + 18f + rows * 34f + 26f
            ensure(h + 10f)
            val tw = (cw - 10) / 2f
            fun table(x: Float, title: String, rows2: List<DueRow>, all: List<DueRow>, total: Long, color: Int, totalLabel: String) {
                box(x, y, tw, h, Color.WHITE, border)
                fillP.color = color
                c.drawRoundRect(RectF(x, y, x + tw, y + 20f), 7f, 7f, fillP)
                c.drawRect(x, y + 10f, x + tw, y + 20f, fillP)
                draw(title, x + 8f, y + 5f, 8.5f, true, Color.WHITE, (tw - 16).toInt(), maxLines = 1)
                val cx = floatArrayOf(x + 6f, x + 78f, x + 160f, x + 212f)
                fillP.color = Color.parseColor("#EEF2F7")
                c.drawRect(x + 1f, y + 20f, x + tw - 1f, y + 38f, fillP)
                draw(t("ব্যক্তি / প্রতিষ্ঠান"), cx[0], y + 25f, 6.8f, true, muted, 70, maxLines = 1)
                draw(t("বিবরণ ও তারিখ"), cx[1], y + 25f, 6.8f, true, muted, 78, maxLines = 1)
                draw(t("পরিমাণ"), cx[2], y + 25f, 6.8f, true, muted, 48, Layout.Alignment.ALIGN_OPPOSITE, 1)
                draw(t("অবস্থা"), cx[3], y + 25f, 6.8f, true, muted, 46, Layout.Alignment.ALIGN_CENTER, 1)
                rows2.forEachIndexed { i, d ->
                    val ry = y + 40f + i * 34f
                    draw(d.party, cx[0], ry + 3f, 7.6f, true, ink, 70, maxLines = 2)
                    draw(d.lastNote, cx[1], ry + 3f, 7f, false, ink, 78, maxLines = 2)
                    draw(SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(d.lastTs)), cx[1], ry + 21f, 6.3f, false, muted, 78, maxLines = 1)
                    draw(money(d.outstanding), cx[2], ry + 3f, 8f, true, if (d.outstanding > 0) color else muted, 48, Layout.Alignment.ALIGN_OPPOSITE, 1)
                    chip(t(if (d.outstanding > 0) "বকেয়া" else "পরিশোধিত"), cx[3], ry + 4f, 44f, if (d.outstanding > 0) color else muted)
                    lineP.color = border
                    c.drawLine(x + 6f, ry + 33f, x + tw - 6f, ry + 33f, lineP)
                }
                if (all.size > rows2.size) draw(t("…আরও ${all.size - rows2.size} জন"), cx[0], y + 40f + rows2.size * 34f, 6.8f, false, muted, 120, maxLines = 1)
                val ty = y + h - 24f
                fillP.color = Color.parseColor("#F1F5F9")
                c.drawRect(x + 1f, ty, x + tw - 1f, y + h - 1f, fillP)
                draw(t(totalLabel), x + 8f, ty + 7f, 7.6f, true, ink, (tw - 90).toInt(), maxLines = 1)
                draw(money(total), x + tw - 84f, ty + 6f, 9f, true, color, 76, Layout.Alignment.ALIGN_OPPOSITE, 1)
            }
            table(M.toFloat(), t("কার কাছে কত পাবো (পাওনা)"), rec, st.receivables, st.totalReceivable, Color.parseColor("#065F46"), "সর্বমোট পাওনা (বর্তমান বকেয়া)")
            table(M + tw + 10f, t("আমার কাছে কে কত পাবে (দেনা)"), pay, st.payables, st.totalPayable, Color.parseColor("#9A3412"), "সর্বমোট দেনা (বর্তমান বকেয়া)")
            y += h + 12f
        }

        private fun kindColor(kind: String): Int = when (kind) {
            Kinds.INCOME -> green; Kinds.EXPENSE -> red
            Kinds.LEND, Kinds.CREDIT_SALE -> blue; Kinds.BORROW, Kinds.CREDIT_PURCHASE -> orange
            else -> Color.parseColor("#0D9488")
        }

        private fun ledger() {
            val cols = floatArrayOf(M + 4f, M + 52f, M + 232f, M + 316f, M + 372f, M + 448f)
            val dayF = SimpleDateFormat("dd MMM", Locale.getDefault())
            fun headerRow() {
                fillP.color = Color.parseColor("#1E293B")
                c.drawRect(M.toFloat(), y, (M + cw).toFloat(), y + 22f, fillP)
                val hs = listOf(t("তারিখ"), t("বিবরণ"), t("খাত"), t("ধরন"), t("আয় / ব্যয় (৳)"), t("নগদ স্থিতি (৳)"))
                val ws = intArrayOf(44, 170, 80, 52, 72, 83)
                hs.forEachIndexed { i, s -> draw(s, cols[i], y + 6f, 7.4f, true, Color.WHITE, ws[i], if (i >= 4) Layout.Alignment.ALIGN_OPPOSITE else Layout.Alignment.ALIGN_NORMAL, 1) }
                y += 22f
            }
            ensure(70f)
            headerRow()
            var zebra = false
            fun row(date: String, details: String, cat: String, kind: String?, amount: String, amountColor: Int, balance: Long, dim: Boolean = false) {
                val dl = layout(details, 7.6f, false, if (dim) muted else ink, 170, maxLines = 3)
                val rh = maxOf(24f, dl.height + 10f)
                if (y + rh > H - 46) { begin(); headerRow() }
                fillP.color = if (zebra) Color.parseColor("#F8FAFC") else Color.WHITE
                c.drawRect(M.toFloat(), y, (M + cw).toFloat(), y + rh, fillP)
                zebra = !zebra
                draw(date, cols[0], y + 6f, 7f, false, muted, 46, maxLines = 1)
                c.save(); c.translate(cols[1], y + 5f); dl.draw(c); c.restore()
                draw(cat, cols[2], y + 6f, 7f, false, ink, 82, maxLines = 2)
                if (kind != null) chip(t(Kinds.label(kind)), cols[3], y + 6f, 54f, kindColor(kind))
                draw(amount, cols[4], y + 6f, 7.8f, true, amountColor, 72, Layout.Alignment.ALIGN_OPPOSITE, 1)
                draw(money(balance), cols[5], y + 6f, 7.8f, true, if (balance < 0) red else ink, 83, Layout.Alignment.ALIGN_OPPOSITE, 1)
                lineP.color = border
                c.drawLine(M.toFloat(), y + rh, (M + cw).toFloat(), y + rh, lineP)
                y += rh
            }
            row("", t("আগের নগদ জের (Opening Balance)"), t("প্রারম্ভিক জের"), null, "", muted, st.openingCash, dim = true)
            st.rows.forEach { r ->
                val tx = r.txn
                val cash = Kinds.cash(tx.kind)
                val shown = when {
                    cash > 0 -> "+" + money(tx.amountMinor)
                    cash < 0 -> "-" + money(tx.amountMinor)
                    else -> "(" + money(tx.amountMinor) + ")"
                }
                val details = (tx.note.ifBlank { tx.category }) + if (tx.party.isNotBlank()) " · ${tx.party}" else ""
                row(dayF.format(Date(tx.ts)), details, tx.category, tx.kind, shown, if (cash > 0) green else if (cash < 0) red else muted, r.balance)
            }
            ensure(30f)
            fillP.color = Color.parseColor("#E2E8F0")
            c.drawRect(M.toFloat(), y, (M + cw).toFloat(), y + 28f, fillP)
            draw(t("সর্বমোট: প্রারম্ভিক ${money(st.openingCash)} + নগদ আসা ${money(st.cashIn)} − নগদ যাওয়া ${money(st.cashOut)} = শেষ স্থিতি ${money(st.closingCash)}"), M + 6f, y + 6f, 8f, true, ink, cw - 12, maxLines = 2)
            y += 40f
        }

        private fun insights() {
            val lines = mutableListOf<String>()
            lines += if (st.income > 0 || st.expense > 0) {
                if (st.profit >= 0) t("মুনাফা: ${money(st.profit)} (আয়ের ${"%.1f".format(Locale.US, Ledger.percent(st.profit, st.income))}%)")
                else t("ক্ষতি: ব্যয় আয়ের চেয়ে ${money(-st.profit)} বেশি")
            } else t("এই সময়ে আয় বা ব্যয়ের কোনো এন্ট্রি নেই")
            st.expenseByCategory.firstOrNull()?.let { lines += t("সবচেয়ে বেশি খরচ: ${it.first} (${money(it.second)}, ব্যয়ের ${"%.1f".format(Locale.US, Ledger.percent(it.second, st.expense))}%)") }
            lines += t("নগদ প্রবাহ: আসা ${money(st.cashIn)}, যাওয়া ${money(st.cashOut)}, নিট ${money(st.cashIn - st.cashOut)}")
            lines += t("নিট দেনা-পাওনা: পাওনা ${money(st.totalReceivable)} − দেনা ${money(st.totalPayable)} = ${money(st.netDue)}")
            val h = 34f + lines.size * 20f
            ensure(h + 8f)
            box(M.toFloat(), y, cw.toFloat(), h, Color.WHITE, border)
            draw(t("আর্থিক পর্যবেক্ষণ (হিসাব থেকে)"), M + 10f, y + 9f, 9f, true, ink, cw - 20, maxLines = 1)
            lines.forEachIndexed { i, s -> draw("• $s", M + 12f, y + 28f + i * 20f, 8.4f, false, ink, cw - 24, maxLines = 2) }
            y += h + 10f
        }

        private fun renderAll() {
            begin()
            header()
            section("১. একনজরে সারসংক্ষেপ", "মাসের নগদ প্রবাহ, ব্যয়ের হার ও হাতে থাকা তহবিলের চিত্র")
            kpis()
            section("২. আয়ের উৎস ও খাতভিত্তিক ব্যয়ের বিশ্লেষণ", "কোন খাতে কত টাকা এসেছে এবং কোথায় সবচেয়ে বেশি খরচ হয়েছে")
            categoriesAndChart()
            section("৩. দেনা-পাওনার বিস্তারিত খতিয়ান", "কার কাছে কত পাবো ও কাকে কত দিতে হবে, বর্তমান বকেয়াসহ")
            duesTables()
            section("৪. প্রতিদিনের পূর্ণাঙ্গ খতিয়ান", "প্রতিটি লেনদেন, খাত ও ক্রমপুঞ্জিত নগদ স্থিতি (Running Balance)")
            ledger()
            section("৫. আর্থিক পর্যবেক্ষণ", "হিসাবের সংখ্যা থেকে সরাসরি পাওয়া তথ্য")
            insights()
            finish()
        }
    }
}
