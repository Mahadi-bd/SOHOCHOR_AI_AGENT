package com.sahachor.app.core

/**
 * Notices when a message looks like a password, PIN, OTP, card number or key, so the app can stop it
 * before it goes to an AI server and offer the encrypted Vault instead.
 */
object SecretGuard {
    private val bengaliWords = listOf("পাসওয়ার্ড", "পাসকোড", "ওটিপি", "সিক্রেট", "পিন নম্বর", "পিন কোড", "কার্ড নম্বর", "কার্ডের নম্বর", "সিভিভি", "গোপন কোড")
    private val englishWords = Regex("(?<![a-z])(password|passwd|passcode|otp|pin|cvv|secret|api[ _-]?key|card number)(?![a-z])")
    private val trailing = Regex("[.,;:!?।)\\]}\"'”’]+$")
    private val cardLike = Regex("(?<!\\d)(?:\\d[ -]?){13,19}(?!\\d)")

    /** Bengali "য়" can be one character or two; make both forms equal before comparing. */
    private fun norm(s: String) = s.replace("\u09DF", "\u09AF\u09BC").lowercase()

    fun looksSecret(text: String): Boolean {
        val t = norm(text)
        if (bengaliWords.any { t.contains(norm(it)) } || englishWords.containsMatchIn(t)) return true
        if (cardLike.findAll(t).any { luhn(it.value.filter(Char::isDigit)) }) return true
        return text.split(Regex("\\s+")).any { raw ->
            val w = raw.replace(trailing, "")
            w.length in 8..64 && !w.contains("://") && !w.contains("www.") && !w.contains('@') &&
                w.any { it.isUpperCase() } && w.any { it.isLowerCase() } && w.any { it.isDigit() } && w.any { !it.isLetterOrDigit() }
        }
    }

    private fun luhn(d: String): Boolean {
        if (d.length !in 13..19) return false
        var sum = 0
        d.reversed().forEachIndexed { i, c ->
            var n = c - '0'
            if (i % 2 == 1) { n *= 2; if (n > 9) n -= 9 }
            sum += n
        }
        return sum % 10 == 0
    }
}
