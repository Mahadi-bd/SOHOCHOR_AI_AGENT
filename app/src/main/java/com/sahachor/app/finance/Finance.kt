package com.sahachor.app.finance

import java.util.Calendar

/** Money is kept as whole poisha (1 taka = 100), so sums never drift like decimal numbers do. */
object Money {
    private val bengaliDigits = "০১২৩৪৫৬৭৮৯"

    /** "৫৫০", "1,250.50", "৳ 300", "500 টাকা" all work. Returns poisha, or null when it is not a positive amount. */
    fun parse(text: String): Long? {
        val latin = text.map { c -> bengaliDigits.indexOf(c).let { if (it >= 0) ('0' + it) else c } }.joinToString("")
        val cleaned = latin.replace(",", "").replace("৳", "").replace("টাকা", "").replace("tk", "", ignoreCase = true).replace("taka", "", ignoreCase = true).trim()
        val value = cleaned.toBigDecimalOrNull() ?: return null
        val minor = value.movePointRight(2).setScale(0, java.math.RoundingMode.HALF_UP).toLong()
        return if (minor > 0) minor else null
    }

    fun format(minor: Long): String {
        val whole = minor / 100
        val frac = (minor % 100).toInt()
        val grouped = String.format(java.util.Locale.US, "%,d", whole)
        return "৳" + grouped + if (frac == 0) "" else "." + frac.toString().padStart(2, '0')
    }
}

data class Summary(val income: Long, val expense: Long, val byCategory: List<Pair<String, Long>>) {
    val balance: Long get() = income - expense
}

object Finance {
    val expenseCategories = listOf("খাবার", "বাজার", "যাতায়াত", "বিল", "বাসা ভাড়া", "স্বাস্থ্য", "শিক্ষা", "বিনোদন", "কেনাকাটা", "অন্যান্য")
    val incomeCategories = listOf("বেতন", "ব্যবসা", "উপহার", "অন্যান্য")
    val shopExpenseCategories = listOf("মাল কেনা", "দোকান ভাড়া", "কর্মচারী বেতন", "বিদ্যুৎ বিল", "পরিবহন", "মেরামত", "বিজ্ঞাপন", "অন্যান্য")
    val shopIncomeCategories = listOf("বিক্রয়", "সেবা আয়", "অন্যান্য আয়")

    fun expenseCategoriesFor(bookKind: String) = if (bookKind == "shop") shopExpenseCategories else expenseCategories
    fun incomeCategoriesFor(bookKind: String) = if (bookKind == "shop") shopIncomeCategories else incomeCategories
    private val months = listOf("জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন", "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর")

    private fun monthStart(offset: Int, now: Long): Calendar = Calendar.getInstance(java.util.Locale.ROOT).apply {
        timeInMillis = now
        set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
        add(Calendar.MONTH, offset)
    }

    /** [from, to) in milliseconds for the month that is `offset` months from now (0 = this month, -1 = last month). */
    fun monthRange(offset: Int, now: Long = System.currentTimeMillis()): Pair<Long, Long> {
        val start = monthStart(offset, now)
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return Pair(start.timeInMillis, end.timeInMillis)
    }

    /** Month name (Bengali, translated on screen) and year. */
    fun monthParts(offset: Int, now: Long = System.currentTimeMillis()): Pair<String, Int> {
        val c = monthStart(offset, now)
        return Pair(months[c.get(Calendar.MONTH)], c.get(Calendar.YEAR))
    }

    fun monthLabel(offset: Int, now: Long = System.currentTimeMillis()): String {
        val c = monthStart(offset, now)
        return months[c.get(Calendar.MONTH)] + " " + c.get(Calendar.YEAR)
    }

    /** "2026-12" to its range, or null. */
    fun rangeOfYearMonth(ym: String): Pair<Long, Long>? {
        val m = Regex("^(\\d{4})-(\\d{1,2})$").matchEntire(ym.trim()) ?: return null
        val y = m.groupValues[1].toInt(); val mo = m.groupValues[2].toInt()
        if (mo !in 1..12) return null
        val start = Calendar.getInstance(java.util.Locale.ROOT).apply { clear(); set(y, mo - 1, 1) }
        val end = (start.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
        return Pair(start.timeInMillis, end.timeInMillis)
    }

    /** "2026-12-08" to the start of that day (noon, so time zones cannot push it into another day), or null. */
    fun parseDate(text: String): Long? {
        val m = Regex("^(\\d{4})-(\\d{1,2})-(\\d{1,2})$").matchEntire(text.trim()) ?: return null
        val (y, mo, d) = m.destructured
        if (mo.toInt() !in 1..12 || d.toInt() !in 1..31) return null
        return Calendar.getInstance(java.util.Locale.ROOT).apply { clear(); set(y.toInt(), mo.toInt() - 1, d.toInt(), 12, 0, 0) }.timeInMillis
    }

    fun summarize(kinds: List<String>, amounts: List<Long>, categories: List<String>): Summary {
        var income = 0L; var expense = 0L
        val cat = linkedMapOf<String, Long>()
        for (i in kinds.indices) {
            if (kinds[i] == "income") income += amounts[i] else { expense += amounts[i]; cat[categories[i]] = (cat[categories[i]] ?: 0L) + amounts[i] }
        }
        return Summary(income, expense, cat.entries.sortedByDescending { it.value }.map { Pair(it.key, it.value) })
    }

    /** A named period as [from, to) with a label: today, week, month, last_month, YYYY-MM or all. Null when unknown. */
    fun range(period: String, now: Long): Triple<Long, Long, String>? {
        val p = period.trim().lowercase(java.util.Locale.ROOT).ifEmpty { "month" }
        return when (p) {
            "today" -> Triple(Calendar.getInstance(java.util.Locale.ROOT).apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }.timeInMillis, now + 1, "আজ")
            "week" -> Triple(now - 7 * 86_400_000L, now + 1, "শেষ ৭ দিন")
            "month" -> monthRange(0, now).let { Triple(it.first, it.second, monthLabel(0, now)) }
            "last_month" -> monthRange(-1, now).let { Triple(it.first, it.second, monthLabel(-1, now)) }
            "all" -> Triple(0L, Long.MAX_VALUE, "সব সময়")
            else -> rangeOfYearMonth(p)?.let { Triple(it.first, it.second, p) }
        }
    }

    fun cleanKind(raw: String): String = if (raw.trim().lowercase() in setOf("income", "আয়", "earning", "received")) "income" else "expense"
}
