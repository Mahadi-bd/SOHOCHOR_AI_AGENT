package com.sahachor.app.finance

import com.sahachor.app.data.Book
import com.sahachor.app.data.Txn
import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class LedgerTest {
    private val shop = Book(id = 2, name = "আমার দোকান", kind = "shop", openingMinor = 0L, createdAt = 0L)
    private fun day(d: Int, h: Int = 10) = Calendar.getInstance().apply { clear(); set(2026, 11, d, h, 0, 0) }.timeInMillis
    private var seq = 0L
    private fun e(kind: String, taka: Long, party: String = "", cat: String = "", d: Int = 8) =
        Txn(id = ++seq, ts = day(d, 8 + seq.toInt()), kind = kind, amountMinor = taka * 100, category = cat.ifEmpty { Kinds.label(kind) }, note = "", bookId = 2, party = party)

    private val from = day(1)
    private val to = Calendar.getInstance().apply { clear(); set(2027, 0, 1) }.timeInMillis

    /** The example of a whole shop day: income 10000, expense 500, a loan of 5000, income 600, and some dues. */
    private val dayBook = listOf(
        e(Kinds.INCOME, 10000, cat = "বিক্রয়"), e(Kinds.EXPENSE, 500, cat = "মাল কেনা"), e(Kinds.BORROW, 5000, "করিম"), e(Kinds.INCOME, 600, cat = "বিক্রয়"),
        e(Kinds.CREDIT_SALE, 1200, "রহিম"), e(Kinds.COLLECT, 700, "রহিম"), e(Kinds.LEND, 300, "সুমন"), e(Kinds.REPAY, 1000, "করিম"), e(Kinds.CREDIT_PURCHASE, 800, "সুপার স্টোর"),
    )

    @Test fun cashProfitAndDuesAddUp() {
        val s = Ledger.statement(shop, dayBook, from, to)
        assertEquals(11800_00L, s.income)                      // 10000 + 600 + 1200 on credit
        assertEquals(1300_00L, s.expense)                      // 500 + 800 on credit
        assertEquals(10500_00L, s.profit)
        assertEquals(16300_00L, s.cashIn)                      // 10000 + 5000 + 600 + 700
        assertEquals(1800_00L, s.cashOut)                      // 500 + 300 + 1000
        assertEquals(14500_00L, s.closingCash)
        assertEquals(800_00L, s.totalReceivable)               // রহিম 500 + সুমন 300
        assertEquals(4800_00L, s.totalPayable)                 // করিম 4000 + সুপার স্টোর 800
        assertEquals(-4000_00L, s.netDue)
        assertEquals(listOf("রহিম", "সুমন"), s.receivables.map { it.party })
    }

    @Test fun runningBalanceFollowsEveryRow() {
        val s = Ledger.statement(shop, dayBook, from, to)
        assertEquals(listOf(10000_00L, 9500_00L, 14500_00L, 15100_00L, 15100_00L, 15800_00L, 15500_00L, 14500_00L, 14500_00L), s.rows.map { it.balance })
        assertEquals(0L, s.rows[4].cashDelta)                  // a credit sale moves no cash
    }

    @Test fun earlierEntriesCarryOverAsTheOpeningBalance() {
        val book = shop.copy(openingMinor = 2000_00L)
        val all = listOf(
            Txn(id = 90, ts = day(1) - 86_400_000L * 40, kind = Kinds.INCOME, amountMinor = 3000_00L, category = "বিক্রয়", note = "", bookId = 2),
            Txn(id = 91, ts = day(5), kind = Kinds.EXPENSE, amountMinor = 500_00L, category = "ভাড়া", note = "", bookId = 2),
        )
        val s = Ledger.statement(book, all, from, to)
        assertEquals(5000_00L, s.openingCash)
        assertEquals(4500_00L, s.closingCash)
        assertEquals(1, s.rows.size)
        assertEquals(500_00L, s.expense)
    }

    @Test fun duesCountEverythingUpToTheEndOfThePeriod() {
        val november = Txn(id = 1, ts = day(1) - 86_400_000L * 20, kind = Kinds.LEND, amountMinor = 900_00L, category = "ধার", note = "", bookId = 2, party = "রহিম")
        val s = Ledger.statement(shop, listOf(november), from, to)
        assertEquals(900_00L, s.totalReceivable)
        assertTrue(s.rows.isEmpty())
    }

    @Test fun categoriesAreRankedAndWeeksAreSplit() {
        val s = Ledger.statement(shop, dayBook, from, to)
        assertEquals("ধারে ক্রয়", s.expenseByCategory.first().first)
        val weeks = Ledger.weeklyExpense(s.rows)
        assertEquals(5, weeks.size)
        assertEquals(1300_00L, weeks.sum())
        assertEquals(1300_00L, weeks[1])                       // day 8 is in the second week
    }

    @Test fun wordsAndKindsAreUnderstood() {
        assertEquals(Kinds.BORROW, Kinds.normalize("ধার নিলাম"))
        assertEquals(Kinds.LEND, Kinds.normalize("ধার_দিলাম"))
        assertEquals(Kinds.COLLECT, Kinds.normalize("Collected"))
        assertEquals(Kinds.CREDIT_SALE, Kinds.normalize("credit sale"))
        assertEquals(Kinds.INCOME, Kinds.normalize("  ইনকাম "))
        assertNull(Kinds.normalize("something else"))
        assertTrue(Kinds.needsParty(Kinds.REPAY) && !Kinds.needsParty(Kinds.INCOME))
        assertEquals(1, Kinds.cash(Kinds.BORROW)); assertEquals(-1, Kinds.cash(Kinds.LEND)); assertEquals(0, Kinds.cash(Kinds.CREDIT_PURCHASE))
    }

    @Test fun periodsAreNamed() {
        val now = day(15)
        val (f, t, label) = Finance.range("month", now)!!
        assertTrue(now in f until t)
        assertEquals("ডিসেম্বর 2026", label)
        assertEquals(Finance.range("2026-12", now)!!.first, f)
        assertEquals(0L, Finance.range("all", now)!!.first)
        assertNull(Finance.range("someday", now))
    }
}
