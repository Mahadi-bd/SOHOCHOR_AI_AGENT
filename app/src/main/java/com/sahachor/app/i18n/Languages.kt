package com.sahachor.app.i18n

class Language(val code: String, val native: String, val english: String, val rtl: Boolean = false, val speech: String = code)

object Languages {
    /** Bengali (the source language) and English are built in; every other language is translated once with the user's own AI key and kept on the phone. */
    val all = listOf(
        Language("bn", "বাংলা", "Bengali", speech = "bn-BD"),
        Language("en", "English", "English", speech = "en-US"),
        Language("hi", "हिन्दी", "Hindi", speech = "hi-IN"),
        Language("ur", "اردو", "Urdu", rtl = true, speech = "ur-PK"),
        Language("ar", "العربية", "Arabic", rtl = true, speech = "ar-SA"),
        Language("fa", "فارسی", "Persian", rtl = true, speech = "fa-IR"),
        Language("he", "עברית", "Hebrew", rtl = true, speech = "he-IL"),
        Language("es", "Español", "Spanish", speech = "es-ES"),
        Language("fr", "Français", "French", speech = "fr-FR"),
        Language("de", "Deutsch", "German", speech = "de-DE"),
        Language("pt", "Português", "Portuguese", speech = "pt-BR"),
        Language("it", "Italiano", "Italian", speech = "it-IT"),
        Language("nl", "Nederlands", "Dutch", speech = "nl-NL"),
        Language("ru", "Русский", "Russian", speech = "ru-RU"),
        Language("uk", "Українська", "Ukrainian", speech = "uk-UA"),
        Language("pl", "Polski", "Polish", speech = "pl-PL"),
        Language("tr", "Türkçe", "Turkish", speech = "tr-TR"),
        Language("zh", "中文", "Chinese (Simplified)", speech = "zh-CN"),
        Language("ja", "日本語", "Japanese", speech = "ja-JP"),
        Language("ko", "한국어", "Korean", speech = "ko-KR"),
        Language("id", "Bahasa Indonesia", "Indonesian", speech = "id-ID"),
        Language("ms", "Bahasa Melayu", "Malay", speech = "ms-MY"),
        Language("th", "ไทย", "Thai", speech = "th-TH"),
        Language("vi", "Tiếng Việt", "Vietnamese", speech = "vi-VN"),
        Language("ta", "தமிழ்", "Tamil", speech = "ta-IN"),
        Language("te", "తెలుగు", "Telugu", speech = "te-IN"),
        Language("mr", "मराठी", "Marathi", speech = "mr-IN"),
        Language("ne", "नेपाली", "Nepali", speech = "ne-NP"),
        Language("sw", "Kiswahili", "Swahili", speech = "sw-KE"),
    )

    fun byCode(code: String): Language = all.firstOrNull { it.code == code } ?: all.first()
    fun englishName(code: String): String = byCode(code).english

    /** The language used for listening and for reading answers aloud: the app language unless a specific one was chosen. */
    fun voiceTag(setting: String, appLanguage: String): String = if (setting == "auto" || setting.isBlank()) byCode(appLanguage).speech else setting

    fun nativeOfTag(tag: String): String = all.firstOrNull { it.speech.equals(tag, ignoreCase = true) }?.native ?: tag
}
