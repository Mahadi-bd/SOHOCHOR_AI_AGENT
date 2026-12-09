package com.sahachor.app.finance

import org.junit.Assert.*
import org.junit.Test
import java.util.Calendar

class FinanceTest {
    private val dec8 = Calendar.getInstance().apply { clear(); set(2026, 11, 8, 12, 0, 0) }.timeInMillis

    @Test fun amountsAreReadInBengaliAndEnglish() {
        assertEquals(55000L, Money.parse("৫৫০"))
        assertEquals(125050L, Money.parse("1,250.50"))
        assertEquals(30000L, Money.parse("৳ 300"))
        assertEquals(50000L, Money.parse("500 টাকা"))
        assertNull(Money.parse("abc")); assertNull(Money.parse("0")); assertNull(Money.parse("-5"))
    }

    @Test fun amountsAreShownWithGroupingAndOnlyNeededDecimals() {
        assertEquals("৳550", Money.format(55000L))
        assertEquals("৳1,250.50", Money.format(125050L))
        assertEquals("৳0.05", Money.format(5L))
    }

    @Test fun monthsAreRangesThatTouchEachOther() {
        val (from, to) = Finance.monthRange(0, dec8)
        assertTrue(dec8 in from until to)
        assertTrue((to - from) / 86_400_000L in 28L..31L)
        assertEquals(from, Finance.monthRange(-1, dec8).second)
        assertEquals("ডিসেম্বর 2026", Finance.monthLabel(0, dec8))
        assertEquals("নভেম্বর 2026", Finance.monthLabel(-1, dec8))
        assertEquals(Finance.monthRange(0, dec8), Finance.rangeOfYearMonth("2026-12"))
        assertNull(Finance.rangeOfYearMonth("2026-13"))
    }

    @Test fun datesAreParsedStrictly() {
        assertNotNull(Finance.parseDate("2026-12-08"))
        assertNull(Finance.parseDate("2026-13-01")); assertNull(Finance.parseDate("08-12-2026")); assertNull(Finance.parseDate("আজ"))
    }

    @Test fun summaryAddsUpAndRanksCategories() {
        val s = Finance.summarize(listOf("expense", "expense", "income", "expense"), listOf(30000L, 20000L, 100000L, 5000L), listOf("খাবার", "বাজার", "বেতন", "খাবার"))
        assertEquals(100000L, s.income); assertEquals(55000L, s.expense); assertEquals(45000L, s.balance)
        assertEquals(listOf(Pair("খাবার", 35000L), Pair("বাজার", 20000L)), s.byCategory)
        assertEquals("income", Finance.cleanKind("আয়")); assertEquals("expense", Finance.cleanKind("Expense")); assertEquals("expense", Finance.cleanKind("foo"))
    }
}
