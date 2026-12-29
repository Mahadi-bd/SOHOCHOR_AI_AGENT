package com.sahachor.app.docs

import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test

class DocBlocksTest {
    @Test fun cardsBarsSubtitleAndTagAreParsed() {
        val args = JSONObject("""{"title":"রিপোর্ট","subtitle":"মাসিক","tag":"রিপোর্ট","sections":[{"heading":"সারাংশ","stats":[{"label":"আয়","value":"৳১০,০০০","note":"+৫%"},{"label":"","value":"x"}],"bars":[{"label":"খাবার","value":"3,000","display":"৳৩,০০০"},{"label":"ভাড়া","value":5000},{"label":"bad","value":"abc"}]}]}""")
        val d = SpecParser.doc(args)!!
        assertEquals("মাসিক", d.subtitle)
        assertEquals("রিপোর্ট", d.tag)
        assertEquals(1, d.blocks.filterIsInstance<Block.Stats>().single().items.size)
        val bars = d.blocks.filterIsInstance<Block.Bars>().single()
        assertEquals(2, bars.items.size)
        assertEquals(3000.0, bars.items[0].value, 0.0)
        assertEquals("৳৩,০০০", bars.items[0].display)
    }

    @Test fun wordAndOdtGetTablesForCardsAndBars() {
        val bars = Block.Bars(listOf(BarItem("ক", 10.0, "১০"), BarItem("খ", 5.0, "৫"))).flatten() as Block.Table
        assertEquals(3, bars.rows.size)
        assertEquals(24, bars.rows[1][1].length)
        assertEquals(12, bars.rows[2][1].length)
        val cards = Block.Stats(listOf(Stat("আয়", "৳১০", "+৫%"), Stat("ব্যয়", "৳৪", ""))).flatten() as Block.Table
        assertEquals(listOf("আয়", "ব্যয়"), cards.rows[0])
        assertEquals(listOf("৳১০", "৳৪"), cards.rows[1])
        assertEquals(3, cards.rows.size)
    }
}
