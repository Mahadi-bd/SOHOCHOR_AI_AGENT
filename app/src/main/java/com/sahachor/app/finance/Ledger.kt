package com.sahachor.app.finance

import com.sahachor.app.data.Book
import com.sahachor.app.data.Txn
import java.util.Calendar
import java.util.Locale

/**
 * Kinds of entries in a book of accounts (cash basis, with a ledger of who owes whom):
 * income and expense move cash; lend/borrow move cash and create a due; collect/repay move cash and settle a due;
 * credit sale and credit purchase count as income/expense but move no cash until they are collected or repaid.
 */
object Kinds {
    const val INCOME = "income"
    const val EXPENSE = "expense"
    const val LEND = "lend"
    const val BORROW = "borrow"
    const val COLLECT = "collect"
    const val REPAY = "repay"
    const val CREDIT_SALE = "credit_sale"
    const val CREDIT_PURCHASE = "credit_purchase"
    val all = listOf(INCOME, EXPENSE, LEND, BORROW, COLLECT, REPAY, CREDIT_SALE, CREDIT_PURCHASE)

    fun label(kind: String): String = when (kind) {
        INCOME -> "আয়"
        EXPENSE -> "খরচ"
        LEND -> "ধার দেওয়া"
        BORROW -> "ধার নেওয়া"
        COLLECT -> "ধার ফেরত পাওয়া"
        REPAY -> "ধার শোধ"
        CREDIT_SALE -> "ধারে বিক্রি"
        CREDIT_PURCHASE -> "ধারে ক্রয়"
        else -> kind
    }

    private val synonyms: Map<String, String> = buildMap {
        fun add(kind: String, vararg words: String) = words.forEach { put(it, kind) }
        add(INCOME, "income", "sale", "sales", "revenue", "earning", "earned", "আয়", "ইনকাম", "বিক্রি", "বিক্রয়", "জমা")
        add(EXPENSE, "expense", "spend", "spent", "cost", "payment", "খরচ", "ব্যয়", "ক্রয়", "কেনা", "খরচ_হলো")
        add(LEND, "lend", "lent", "loan_given", "gave_loan", "ধার_দিলাম", "ধার_দেওয়া", "ধার_দিয়েছি", "ঋণ_দিলাম")
        add(BORROW, "borrow", "borrowed", "loan_taken", "took_loan", "ধার_নিলাম", "ধার_নেওয়া", "ধার_নিয়েছি", "ঋণ_নিলাম")
        add(COLLECT, "collect", "collected", "received_back", "repaid_to_me", "ধার_ফেরত", "ধার_ফেরত_পাওয়া", "ধার_ফেরত_পেলাম", "আদায়", "পাওনা_আদায়")
        add(REPAY, "repay", "repaid", "paid_back", "ধার_শোধ", "ধার_পরিশোধ", "ধার_শোধ_করলাম", "পরিশোধ", "দেনা_শোধ")
        add(CREDIT_SALE, "credit_sale", "sale_on_credit", "sold_on_credit", "ধারে_বিক্রি", "বাকিতে_বিক্রি")
        add(CREDIT_PURCHASE, "credit_purchase", "purchase_on_credit", "bought_on_credit", "ধারে_ক্রয়", "ধারে_কেনা", "বাকিতে_কেনা")
    }

    /** Accepts the English names and the common Bengali words (spaces and underscores are the same). Null when unknown. */
    fun normalize(raw: String): String? = synonyms[raw.trim().lowercase(Locale.ROOT).replace(' ', '_').replace('-', '_')]

    /** +1 when cash comes in, -1 when cash goes out, 0 when no cash moves. */
    fun cash(kind: String): Int = when (kind) { INCOME, BORROW, COLLECT -> 1; EXPENSE, LEND, REPAY -> -1; else -> 0 }
    fun needsParty(kind: String) = kind in setOf(LEND, BORROW, COLLECT, REPAY, CREDIT_SALE, CREDIT_PURCHASE)
    fun isIncome(kind: String) = kind == INCOME || kind == CREDIT_SALE
    fun isExpense(kind: String) = kind == EXPENSE || kind == CREDIT_PURCHASE
    fun receivableDelta(kind: String, amount: Long): Long = when (kind) { LEND, CREDIT_SALE -> amount; COLLECT -> -amount; else -> 0L }
    fun payableDelta(kind: String, amount: Long): Long = when (kind) { BORROW, CREDIT_PURCHASE -> amount; REPAY -> -amount; else -> 0L }
}

/** One person or shop and how much is still open with them (after all collections or repayments). */
class DueRow(val party: String, val outstanding: Long, val lastTs: Long, val lastNote: String, val activeInRange: Boolean)

class LedgerRow(val txn: Txn, val cashDelta: Long, val balance: Long)

/** Everything a statement for one period needs: the day book with the running cash balance, profit and loss, and the dues. */
class Statement(
    val openingCash: Long, val income: Long, val expense: Long, val cashIn: Long, val cashOut: Long, val closingCash: Long,
    val incomeByCategory: List<Pair<String, Long>>, val expenseByCategory: List<Pair<String, Long>>,
    val receivables: List<DueRow>, val payables: List<DueRow>, val rows: List<LedgerRow>,
) {
    val profit: Long get() = income - expense
    val totalReceivable: Long get() = receivables.sumOf { it.outstanding }
    val totalPayable: Long get() = payables.sumOf { it.outstanding }
    val netDue: Long get() = totalReceivable - totalPayable
}

object Ledger {
    fun cashDelta(t: Txn): Long = Kinds.cash(t.kind) * t.amountMinor

    private class Acc(val name: String) { var amount = 0L; var lastTs = 0L; var lastNote = ""; var touched = false }

    /** The book's statement for [from, to): entries before `from` only carry the opening balance; dues are counted up to `to`. */
    fun statement(book: Book, all: List<Txn>, from: Long, to: Long): Statement {
        val sorted = all.filter { it.ts < to }.sortedWith(compareBy<Txn>({ it.ts }, { it.id }))
        val before = sorted.filter { it.ts < from }
        val inRange = sorted.filter { it.ts >= from }
        val opening = book.openingMinor + before.sumOf { cashDelta(it) }
        var balance = opening
        val rows = inRange.map { t -> val d = cashDelta(t); balance += d; LedgerRow(t, d, balance) }
        var income = 0L; var expense = 0L; var cashIn = 0L; var cashOut = 0L
        val inc = linkedMapOf<String, Long>()
        val exp = linkedMapOf<String, Long>()
        for (t in inRange) {
            if (Kinds.isIncome(t.kind)) { income += t.amountMinor; inc[t.category] = (inc[t.category] ?: 0L) + t.amountMinor }
            if (Kinds.isExpense(t.kind)) { expense += t.amountMinor; exp[t.category] = (exp[t.category] ?: 0L) + t.amountMinor }
            val c = cashDelta(t)
            if (c > 0) cashIn += c else cashOut += -c
        }
        val rec = linkedMapOf<String, Acc>()
        val pay = linkedMapOf<String, Acc>()
        for (t in sorted) {
            val party = t.party.trim().ifEmpty { if (Kinds.needsParty(t.kind)) "অজানা" else "" }
            if (party.isEmpty()) continue
            val key = party.lowercase(Locale.ROOT)
            val r = Kinds.receivableDelta(t.kind, t.amountMinor)
            val p = Kinds.payableDelta(t.kind, t.amountMinor)
            if (r != 0L) rec.getOrPut(key) { Acc(party) }.apply { amount += r; lastTs = t.ts; lastNote = t.note.ifBlank { t.category }; if (t.ts >= from) touched = true }
            if (p != 0L) pay.getOrPut(key) { Acc(party) }.apply { amount += p; lastTs = t.ts; lastNote = t.note.ifBlank { t.category }; if (t.ts >= from) touched = true }
        }
        fun dues(m: Map<String, Acc>) = m.values.filter { it.amount != 0L || it.touched }.map { DueRow(it.name, it.amount, it.lastTs, it.lastNote, it.touched) }.sortedByDescending { it.outstanding }
        return Statement(
            opening, income, expense, cashIn, cashOut, balance,
            inc.entries.sortedByDescending { it.value }.map { Pair(it.key, it.value) },
            exp.entries.sortedByDescending { it.value }.map { Pair(it.key, it.value) },
            dues(rec), dues(pay), rows,
        )
    }

    /** Expense per week of the month (days 1-7, 8-14, 15-21, 22-28, 29+). */
    fun weeklyExpense(rows: List<LedgerRow>): List<Long> {
        val cal = Calendar.getInstance(Locale.ROOT)
        val buckets = LongArray(5)
        for (r in rows) if (Kinds.isExpense(r.txn.kind)) {
            cal.timeInMillis = r.txn.ts
            buckets[((cal.get(Calendar.DAY_OF_MONTH) - 1) / 7).coerceIn(0, 4)] += r.txn.amountMinor
        }
        return buckets.toList()
    }

    fun percent(part: Long, whole: Long): Double = if (whole <= 0) 0.0 else part * 100.0 / whole
}
