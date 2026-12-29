package com.sahachor.app.agent

import org.json.JSONObject

/**
 * Looks at what the user asked and names the read-only lookups whose answer is needed anyway (this month's accounts, today's tasks,
 * the watched sites). The app fetches those first and hands the data to the model, so common questions are answered from real data
 * even when a small model forgets to call a tool.
 */
object IntentHints {
    private val digits = Regex("[0-9০-৯]")
    private fun has(t: String, vararg w: String) = w.any { t.contains(it) }

    fun plan(text: String): List<Pair<String, JSONObject>> {
        val t = text.lowercase()
        if (t.trimStart().startsWith("/")) return emptyList() // commands carry their own instructions
        val out = mutableListOf<Pair<String, JSONObject>>()
        val money = has(t, "হিসাব", "খরচ", "আয়", "ব্যালেন্স", "দেনা", "পাওনা", "accounts", "expense", "income", "balance")
        val asks = has(t, "সামারি", "সারাংশ", "সারসংক্ষেপ", "summary", "কত", "কেমন", "দেখাও", "দেখি", "বলো", "জানাও", "status", "রিপোর্ট")
        // a number in the message usually means he is recording an entry, not asking about the totals
        if (money && asks && !digits.containsMatchIn(t)) {
            val period = when {
                has(t, "গত মাস", "আগের মাস", "last month") -> "last_month"
                has(t, "আজ", "today") -> "today"
                has(t, "সপ্তাহ", "week") -> "week"
                else -> "month"
            }
            out += Pair("finance_summary", JSONObject().put("period", period))
        }
        if (has(t, "আজকের কাজ", "কাজ বাকি", "কাজের তালিকা", "কাজ কী কী", "my tasks", "todo", "to-do") && !digits.containsMatchIn(t)) out += Pair("list_tasks", JSONObject())
        if (has(t, "নজরদারি", "সাইটে নতুন", "সাইটে কী") && has(t, "নতুন", "কী", "কি", "ফল", "status")) out += Pair("watch_list", JSONObject())
        return out
    }
}
