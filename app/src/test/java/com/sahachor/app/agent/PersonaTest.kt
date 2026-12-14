package com.sahachor.app.agent

import org.junit.Assert.*
import org.junit.Test

class PersonaTest {
    @Test fun stylePromptCarriesRoleToneLengthLanguageAndOwnRules() {
        val p = Persona.build("analyst", "formal", "short", "always cite sources", "Hindi")
        assertTrue(p.contains("corporate analyst") && p.contains("formal") && p.contains("brief") && p.contains("Hindi") && p.contains("always cite sources"))
        assertTrue(Persona.build("nonsense", "x", "y", "", "Bengali").contains("choose the most suitable"))
        assertFalse(Persona.build("hr", "friendly", "detailed", "  ", "English").contains("own standing instructions"))
        assertEquals(7, Persona.roles.size); assertEquals(4, Persona.tones.size); assertEquals("auto", Persona.roles.first().id)
    }

    @Test fun escapedToolCallsAreStillRun() {
        val call = ToolCallParser.parse("{\\\"tool\\\": \\\"finance_summary\\\", \\\"args\\\": {\\\"period\\\": \\\"2026-12\\\"}}")!!
        assertEquals("finance_summary", call.tool)
        assertEquals("2026-12", call.args.getString("period"))
        assertEquals("x", ToolCallParser.parse("{\"tool\": \"x\", \"args\": {}}")!!.tool)
        assertEquals(ReplyGuard.FALLBACK, ReplyGuard.clean("{\\\"tool\\\": \\\"y\\\"}"))
    }

    @Test fun rawToolErrorsNeverReachTheUser() {
        assertTrue(ReplyGuard.looksLikeRawError("{\\*error: \"missing_parameter\"}"))
        assertTrue(ReplyGuard.looksLikeRawError("{\"error\":\"missing_parameter\"}"))
        assertFalse(ReplyGuard.looksLikeRawError("রিমাইন্ডার সেট হয়েছে।"))
        assertEquals(ReplyGuard.FALLBACK, ReplyGuard.clean("{\"error\":\"x\"}"))
        assertEquals("ঠিক আছে", ReplyGuard.clean("TOOL_RESULT create_reminder: ok\nঠিক আছে"))
        assertEquals(ReplyGuard.FALLBACK, ReplyGuard.clean("   "))
    }
}
