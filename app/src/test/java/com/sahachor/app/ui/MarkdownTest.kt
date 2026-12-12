package com.sahachor.app.ui

import org.junit.Assert.*
import org.junit.Test

class MarkdownTest {
    @Test fun boldItalicAndCodeBecomeRanges() {
        val d = Markdown.parse("**ঘন** সাধারণ *বাঁকা* `কোড`")
        assertEquals("ঘন সাধারণ বাঁকা কোড", d.text)
        assertEquals(listOf(MdKind.BOLD, MdKind.ITALIC, MdKind.CODE), d.spans.map { it.kind })
        assertEquals("ঘন", d.text.substring(d.spans[0].start, d.spans[0].end))
        assertEquals("কোড", d.text.substring(d.spans[2].start, d.spans[2].end))
    }

    @Test fun listsHeadingsAndQuotesAreCleaned() {
        val d = Markdown.parse("## শিরোনাম\n- এক\n* দুই\n1. তিন\n> উক্তি")
        assertEquals("শিরোনাম\n• এক\n• দুই\n1. তিন\n▎ উক্তি", d.text)
        assertEquals(MdKind.HEADING2, d.spans.first().kind)
        assertEquals(MdKind.QUOTE, d.spans.last().kind)
    }

    @Test fun codeBlocksAndTablesAreReadable() {
        val d = Markdown.parse("```\nval x = 1\n```\n| নাম | দাম |\n|---|---|\n| চা | ১০ |")
        assertEquals("val x = 1\nনাম  │  দাম\nচা  │  ১০", d.text)
        assertEquals(MdKind.CODE, d.spans.first().kind)
    }

    @Test fun plainTextAndSnakeCaseAreLeftAlone() {
        assertEquals("সাধারণ লেখা, snake_case_name এবং 3 * 4", Markdown.parse("সাধারণ লেখা, snake_case_name এবং 3 * 4").text)
    }
}
