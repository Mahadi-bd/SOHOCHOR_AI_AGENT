package com.sahachor.app.i18n

import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Test
import java.io.File

class I18nTest {
    private val keys = listOf("খরচ", "{#}টি কী · {#}", "মডেল: {#}", "সাবস্ক্রাইব করুন", "যাতায়াত", "সংস্করণ {#}")
    private val dict = mapOf(
        "খরচ" to "Expense", "{#}টি কী · {#}" to "{#} keys · {#}", "মডেল: {#}" to "Model: {#}",
        "সাবস্ক্রাইব করুন" to "Subscribe", "যাতায়াত" to "Transport", "সংস্করণ {#}" to "Version {#}",
    )
    private val core = TranslationCore(keys)

    @Test fun exactAndPaddedTextsAreTranslated() {
        assertEquals("Expense", core.translate("খরচ", dict))
        assertEquals("  Expense ", core.translate("  খরচ ", dict))
        assertEquals("plain English", core.translate("plain English", dict))
        assertEquals("", core.translate("", dict))
    }

    @Test fun textsWithChangingPartsUseTheirTemplate() {
        assertEquals("Model: gemini-flash", core.translate("মডেল: gemini-flash", dict))
        assertEquals("Version 0.3.0", core.translate("সংস্করণ 0.3.0", dict))
        assertEquals("১ keys · Google Gemini", core.translate("১টি কী · Google Gemini", dict))
    }

    @Test fun joinedTextsAreTranslatedPiecePerPiece() {
        assertEquals("Transport · রিকশা ভাড়া", core.translate("যাতায়াত · রিকশা ভাড়া", dict))
        assertEquals("Subscribe · ৳99", core.translate("সাবস্ক্রাইব করুন · ৳99", dict))
        assertEquals("আমার নিজস্ব লেখা", core.translate("আমার নিজস্ব লেখা", dict))
        assertEquals("Subscribe৳99", core.translate("সাবস্ক্রাইব করুন৳99", dict).replace(" ", ""))
    }

    @Test fun bengaliScreensShowBengaliDigits() {
        assertEquals("৫টি কী", TranslationCore.bengaliDigits("5টি কী"))
        assertEquals("HTTP 404", TranslationCore.bengaliDigits("HTTP 404"))
        assertEquals("৳১২৩ খরচ", TranslationCore.bengaliDigits("৳123 খরচ"))
    }

    @Test fun languageListIsSane() {
        assertEquals("Bengali", Languages.englishName("bn"))
        assertEquals("English", Languages.englishName("zzz").let { Languages.englishName("en") })
        assertTrue(Languages.byCode("ar").rtl && Languages.byCode("ur").rtl && !Languages.byCode("hi").rtl)
        assertEquals(Languages.all.size, Languages.all.map { it.code }.toSet().size)
    }

    /** Fails when a screen text was added to the code but the keys file or the English file was not updated (run tools/gen_i18n.py and translate the new text). */
    @Test fun everyScreenTextHasEnglish() {
        val dir = File("src/main/assets/i18n")
        val allKeys = JSONArray(File(dir, "keys.json").readText(Charsets.UTF_8))
        val en = JSONObject(File(dir, "en.json").readText(Charsets.UTF_8))
        val missing = (0 until allKeys.length()).map { allKeys.getString(it) }.filter { !en.has(it) && !TranslationCore.isInternal(it) }
        assertTrue("Missing English for: $missing", missing.isEmpty())
        en.keys().forEach { k -> assertEquals("placeholders differ for $k", k.split("{#}").size, en.getString(k).split("{#}").size) }
    }
}
