package com.sahachor.app.i18n

class Language(val code: String, val native: String, val english: String, val rtl: Boolean = false)

object Languages {
    /** Bengali (the source language) and English are built in; every other language is translated once with the user's own AI key and kept on the phone. */
    val all = listOf(
        Language("bn", "বাংলা", "Bengali"),
        Language("en", "English", "English"),
        Language("hi", "हिन्दी", "Hindi"),
        Language("ur", "اردو", "Urdu", rtl = true),
        Language("ar", "العربية", "Arabic", rtl = true),
        Language("fa", "فارسی", "Persian", rtl = true),
        Language("he", "עברית", "Hebrew", rtl = true),
        Language("es", "Español", "Spanish"),
        Language("fr", "Français", "French"),
        Language("de", "Deutsch", "German"),
        Language("pt", "Português", "Portuguese"),
        Language("it", "Italiano", "Italian"),
        Language("nl", "Nederlands", "Dutch"),
        Language("ru", "Русский", "Russian"),
        Language("uk", "Українська", "Ukrainian"),
        Language("pl", "Polski", "Polish"),
        Language("tr", "Türkçe", "Turkish"),
        Language("zh", "中文", "Chinese (Simplified)"),
        Language("ja", "日本語", "Japanese"),
        Language("ko", "한국어", "Korean"),
        Language("id", "Bahasa Indonesia", "Indonesian"),
        Language("ms", "Bahasa Melayu", "Malay"),
        Language("th", "ไทย", "Thai"),
        Language("vi", "Tiếng Việt", "Vietnamese"),
        Language("ta", "தமிழ்", "Tamil"),
        Language("te", "తెలుగు", "Telugu"),
        Language("mr", "मराठी", "Marathi"),
        Language("ne", "नेपाली", "Nepali"),
        Language("sw", "Kiswahili", "Swahili"),
    )

    fun byCode(code: String): Language = all.firstOrNull { it.code == code } ?: all.first()
    fun englishName(code: String): String = byCode(code).english
}
