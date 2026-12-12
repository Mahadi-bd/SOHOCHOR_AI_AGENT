package com.sahachor.app.ui

import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class MdKind { BOLD, ITALIC, CODE, HEADING1, HEADING2, QUOTE }
class MdSpan(val start: Int, val end: Int, val kind: MdKind)
class MdDoc(val text: String, val spans: List<MdSpan>)

/** Turns the common Markdown an AI writes (bold, italic, headings, bullets, quotes, code, tables) into clean text plus style ranges. */
object Markdown {
    private val inline = Regex("\\*\\*(.+?)\\*\\*|__(.+?)__|`([^`\\n]+)`|(?<![*\\w])\\*([^*\\n]+?)\\*(?![*\\w])")
    private val heading = Regex("^(#{1,6})\\s+(.*)$")
    private val bullet = Regex("^\\s*[-*•]\\s+(.*)$")
    private val quote = Regex("^>\\s?(.*)$")
    private val rule = Regex("^\\s*(-{3,}|\\*{3,}|_{3,})\\s*$")
    private val tableSeparator = Regex("^\\s*\\|[\\s:|-]+\\|\\s*$")

    private fun appendInline(out: StringBuilder, spans: MutableList<MdSpan>, text: String) {
        var last = 0
        for (m in inline.findAll(text)) {
            out.append(text, last, m.range.first)
            val (content, kind) = when {
                m.groupValues[1].isNotEmpty() -> Pair(m.groupValues[1], MdKind.BOLD)
                m.groupValues[2].isNotEmpty() -> Pair(m.groupValues[2], MdKind.BOLD)
                m.groupValues[3].isNotEmpty() -> Pair(m.groupValues[3], MdKind.CODE)
                else -> Pair(m.groupValues[4], MdKind.ITALIC)
            }
            val start = out.length
            out.append(content)
            spans += MdSpan(start, out.length, kind)
            last = m.range.last + 1
        }
        out.append(text, last, text.length)
    }

    fun parse(src: String): MdDoc {
        val items = mutableListOf<Pair<String, Boolean>>() // line, is inside a code block
        var code = false
        for (l in src.replace("\r\n", "\n").split("\n")) {
            if (l.trimStart().startsWith("```")) { code = !code; continue }
            if (!code && tableSeparator.matches(l)) continue
            items += Pair(l, code)
        }
        val out = StringBuilder()
        val spans = mutableListOf<MdSpan>()
        items.forEachIndexed { i, (l, isCode) ->
            if (i > 0) out.append('\n')
            val start = out.length
            val h = if (isCode) null else heading.matchEntire(l.trimEnd())
            val b = if (isCode) null else bullet.matchEntire(l)
            val q = if (isCode) null else quote.matchEntire(l)
            val t = l.trim()
            when {
                isCode -> { out.append(l); spans += MdSpan(start, out.length, MdKind.CODE) }
                h != null -> { appendInline(out, spans, h.groupValues[2]); spans += MdSpan(start, out.length, if (h.groupValues[1].length == 1) MdKind.HEADING1 else MdKind.HEADING2) }
                b != null -> { out.append("• "); appendInline(out, spans, b.groupValues[1]) }
                q != null -> { out.append("▎ "); appendInline(out, spans, q.groupValues[1]); spans += MdSpan(start, out.length, MdKind.QUOTE) }
                rule.matches(l) -> out.append("────────────")
                t.startsWith("|") && t.endsWith("|") && t.length > 2 -> appendInline(out, spans, t.trim('|').split("|").joinToString("  │  ") { it.trim() })
                else -> appendInline(out, spans, l)
            }
        }
        return MdDoc(out.toString(), spans)
    }
}

/** Plain text in the chat's reading size, never translated (user and AI words). */
@Composable
fun RawText(text: String, modifier: Modifier = Modifier, style: TextStyle = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp)) {
    androidx.compose.material3.Text(text, modifier, style = style)
}

/** An AI answer with its Markdown shown as real formatting. */
@Composable
fun MarkdownText(text: String, modifier: Modifier = Modifier) {
    val doc = remember(text) { Markdown.parse(text) }
    val annotated = remember(doc) {
        buildAnnotatedString {
            append(doc.text)
            doc.spans.forEach { sp ->
                val style = when (sp.kind) {
                    MdKind.BOLD -> SpanStyle(fontWeight = FontWeight.Bold)
                    MdKind.ITALIC -> SpanStyle(fontStyle = FontStyle.Italic)
                    MdKind.CODE -> SpanStyle(fontFamily = FontFamily.Monospace, background = Color(0x33FFFFFF))
                    MdKind.HEADING1 -> SpanStyle(fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    MdKind.HEADING2 -> SpanStyle(fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    MdKind.QUOTE -> SpanStyle(fontStyle = FontStyle.Italic, color = Color(0xFFB8C7E0))
                }
                addStyle(style, sp.start, sp.end)
            }
        }
    }
    androidx.compose.material3.Text(annotated, modifier, style = MaterialTheme.typography.bodyLarge.copy(lineHeight = 24.sp))
}
