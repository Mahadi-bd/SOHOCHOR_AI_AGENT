package com.sahachor.app.i18n

private const val PH = "{#}"

/**
 * Looks up the translation of a screen text. The source texts are Bengali strings from the app's code, where changing parts
 * (numbers, names) are written as {#}. Pure logic, so it is unit-tested.
 */
class TranslationCore(keys: List<String>) {
    private class Template(val key: String, val regex: Regex)

    private val bengali = Regex("[\\u0980-\\u09FF]")
    private val templates = keys.filter { it.contains(PH) }.mapNotNull { k ->
        val parts = k.split(PH)
        if (parts.sumOf { it.trim().length } < 2) null
        else Template(k, Regex("^" + parts.joinToString("(.+?)") { Regex.escape(it) } + "$", RegexOption.DOT_MATCHES_ALL))
    }
    private val longKeys = keys.filter { !it.contains(PH) && it.trim().length >= 4 }.sortedByDescending { it.length }

    /** Returns the text in the chosen language, or the input unchanged when nothing matches. */
    fun translate(s: String, dict: Map<String, String>): String {
        if (s.isEmpty() || dict.isEmpty()) return s
        dict[s]?.let { return it }
        val t = s.trim()
        if (t.isEmpty() || !bengali.containsMatchIn(t)) return s
        if (t != s) dict[t]?.let { v -> val at = s.indexOf(t); return s.substring(0, at) + v + s.substring(at + t.length) }
        for (tpl in templates) {
            val m = tpl.regex.matchEntire(s) ?: continue
            val tt = dict[tpl.key] ?: continue
            var i = 0
            return Regex(Regex.escape(PH)).replace(tt) { translate(m.groupValues.getOrNull(++i) ?: "", dict) }
        }
        if (s.contains(" · ")) {
            val parts = s.split(" · ")
            val out = parts.map { translate(it, dict) }
            if (out != parts) return out.joinToString(" · ")
        }
        for (k in longKeys) {
            val v = dict[k] ?: continue
            if (s.startsWith(k)) return v + translate(s.substring(k.length), dict)
            if (s.endsWith(k)) return translate(s.substring(0, s.length - k.length), dict) + v
        }
        return s
    }

    companion object {
        private const val DIGITS = "০১২৩৪৫৬৭৮৯"

        /** Texts that are never shown to the user in a screen (AI prompts, digit tables), so they are not translated. */
        fun isInternal(key: String): Boolean =
            key == DIGITS || key == "৳" || key == "টাকা" || key.startsWith("ব্যবহারকারীর লক্ষ্য") || key.startsWith("তুমি ") || key.contains("টেক্সট:") || key.startsWith("kind is one of") || key == "{#} হিসাব {#}"

        /** In Bengali screens, digits in Bengali sentences are shown as Bengali digits. */
        fun bengaliDigits(s: String): String {
            if (s.none { it in '0'..'9' } || !Regex("[\\u0980-\\u09FF]").containsMatchIn(s)) return s
            return s.map { c -> if (c in '0'..'9') DIGITS[c - '0'] else c }.joinToString("")
        }
    }
}
