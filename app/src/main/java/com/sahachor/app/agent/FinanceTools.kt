package com.sahachor.app.agent

import android.content.Context
import com.sahachor.app.data.Book
import com.sahachor.app.data.BookDao
import com.sahachor.app.data.Txn
import com.sahachor.app.data.TxnDao
import com.sahachor.app.docs.DocumentStore
import com.sahachor.app.finance.DueRow
import com.sahachor.app.finance.Finance
import com.sahachor.app.finance.FinanceReports
import com.sahachor.app.finance.Kinds
import com.sahachor.app.finance.Ledger
import com.sahachor.app.finance.Money
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** What every accounting tool needs: the entries, the books, which book is open on screen, and where reports are saved. */
class FinanceCtx(val txns: TxnDao, val books: BookDao, val activeBook: () -> Long, val appCtx: Context, val store: DocumentStore) {
    /** The book called `name` (or the one open on screen when no name is given), or null. */
    suspend fun resolve(name: String?): Book? {
        val all = books.allOnce()
        val n = name?.trim().orEmpty()
        if (n.isEmpty()) return all.firstOrNull { it.id == activeBook() } ?: all.firstOrNull()
        return all.firstOrNull { it.name.equals(n, ignoreCase = true) } ?: all.firstOrNull { it.name.contains(n, ignoreCase = true) }
    }

    suspend fun noBook(name: String?): ToolResult =
        ToolResult(false, "no book called \"${name ?: ""}\". Books: ${books.allOnce().joinToString(", ") { it.name }}. Use create_book to make a new one.")

    suspend fun cashNow(book: Book): Long = book.openingMinor + txns.allOf(book.id).sumOf { Ledger.cashDelta(it) }
}

private fun dayOf(ms: Long) = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))
private const val KINDS_HELP = "income (money earned or a sale paid in cash), expense (money spent), lend (gave money to someone: they owe the user), borrow (took money: the user owes them), " +
    "collect (someone paid back what they owed), repay (the user paid back what he owed), credit_sale (sold on credit: customer owes), credit_purchase (bought on credit: owed to the supplier)"

class AddTransactionsTool(private val c: FinanceCtx, override val name: String = "add_transactions") : Tool {
    override val help = "Record one or many entries in a book of accounts at once (a whole day can be one call). args: entries (a list of {kind, amount, category (optional), party (the person or shop; required for lend, borrow, collect, repay, credit_sale, credit_purchase), note (optional), date (optional YYYY-MM-DD, default today)}), book (optional name; default is the book open in the app). " +
        "kind is one of: $KINDS_HELP. The word dhar (ধার) is ambiguous: if it is not clear who gave and who took, ask the user before recording. Never guess an amount. A single entry may also be given directly as kind, amount, party, category, note, date"
    override val risk = Risk.MEDIUM

    override suspend fun execute(args: JSONObject): ToolResult {
        val book = c.resolve(args.optString("book")) ?: return c.noBook(args.optString("book"))
        val arr = args.optJSONArray("entries")
        val items = if (arr != null) (0 until arr.length()).mapNotNull { arr.optJSONObject(it) } else listOf(args)
        if (items.isEmpty()) return ToolResult(false, "entries is empty")
        val prepared = mutableListOf<Txn>()
        for ((i, e) in items.withIndex()) {
            val n = i + 1
            val kind = Kinds.normalize(e.optString("kind")) ?: return ToolResult(false, "entry $n: unknown kind \"${e.optString("kind")}\". Use one of: ${Kinds.all.joinToString(", ")}")
            val minor = Money.parse(e.opt("amount")?.toString().orEmpty()) ?: return ToolResult(false, "entry $n: the amount is missing or not a positive number; ask the user")
            val party = e.optString("party").trim()
            if (Kinds.needsParty(kind) && party.isEmpty()) return ToolResult(false, "entry $n ($kind): the person or shop name (party) is missing; ask the user who it is")
            val ts = e.optString("date").takeIf { it.isNotBlank() }?.let { Finance.parseDate(it) ?: return ToolResult(false, "entry $n: date must look like 2026-12-08") } ?: System.currentTimeMillis()
            val category = e.optString("category").trim().ifEmpty { if (kind == Kinds.EXPENSE) "অন্যান্য" else Kinds.label(kind) }.take(40)
            prepared += Txn(ts = ts, kind = kind, amountMinor = minor, category = category, note = e.optString("note").trim().take(120), bookId = book.id, party = party.take(60))
        }
        val lines = prepared.map { t -> "#${c.txns.insert(t)} ${Kinds.label(t.kind)} ${Money.format(t.amountMinor)} · ${t.category}" + (if (t.party.isEmpty()) "" else " · ${t.party}") + " · ${dayOf(t.ts)}" }
        val st = Ledger.statement(book, c.txns.allOf(book.id), 0L, Long.MAX_VALUE)
        return ToolResult(true, "recorded ${lines.size} in \"${book.name}\":\n" + lines.joinToString("\n") +
            "\ncash in hand now: ${Money.format(st.closingCash)} · owed to the user: ${Money.format(st.totalReceivable)} · the user owes: ${Money.format(st.totalPayable)}")
    }
}

class FinanceSummaryTool(private val c: FinanceCtx) : Tool {
    override val name = "finance_summary"
    override val help = "Statement of a book for a period: opening cash, income, expense, profit, cash in and out, closing cash, expense by category, who owes what, and the entries. args: period (today, week, month, last_month, YYYY-MM, or all; default month), book (optional name). Use it before any report and never invent numbers"
    override val risk = Risk.LOW

    override suspend fun execute(args: JSONObject): ToolResult {
        val book = c.resolve(args.optString("book")) ?: return c.noBook(args.optString("book"))
        val (from, to, label) = Finance.range(args.optString("period"), System.currentTimeMillis()) ?: return ToolResult(false, "period must be today, week, month, last_month, YYYY-MM or all")
        val st = Ledger.statement(book, c.txns.allOf(book.id), from, to)
        val sb = StringBuilder("\"${book.name}\" · $label: opening cash ${Money.format(st.openingCash)}, income ${Money.format(st.income)}, expense ${Money.format(st.expense)}, profit ${Money.format(st.profit)}, cash in ${Money.format(st.cashIn)}, cash out ${Money.format(st.cashOut)}, closing cash ${Money.format(st.closingCash)}, ${st.rows.size} entries\n")
        if (st.expenseByCategory.isNotEmpty()) sb.append("expense by category: ").append(st.expenseByCategory.joinToString("; ") { "${it.first} ${Money.format(it.second)}" }).append('\n')
        if (st.incomeByCategory.isNotEmpty()) sb.append("income by category: ").append(st.incomeByCategory.joinToString("; ") { "${it.first} ${Money.format(it.second)}" }).append('\n')
        if (st.receivables.isNotEmpty()) sb.append("owed to the user (receivable ${Money.format(st.totalReceivable)}): ").append(st.receivables.joinToString("; ") { "${it.party} ${Money.format(it.outstanding)}" }).append('\n')
        if (st.payables.isNotEmpty()) sb.append("the user owes (payable ${Money.format(st.totalPayable)}): ").append(st.payables.joinToString("; ") { "${it.party} ${Money.format(it.outstanding)}" }).append('\n')
        st.rows.takeLast(40).forEach { r -> sb.append("#${r.txn.id} ${dayOf(r.txn.ts)} ${Kinds.label(r.txn.kind)} ${Money.format(r.txn.amountMinor)} ${r.txn.category}${if (r.txn.party.isEmpty()) "" else " · " + r.txn.party}${if (r.txn.note.isEmpty()) "" else " · " + r.txn.note} → cash ${Money.format(r.balance)}\n") }
        return ToolResult(true, sb.toString().trim())
    }
}

class ListDuesTool(private val c: FinanceCtx) : Tool {
    override val name = "list_dues"
    override val help = "Who owes the user and whom the user owes, with the amount still open. args: book (optional name)"
    override val risk = Risk.LOW
    override suspend fun execute(args: JSONObject): ToolResult {
        val book = c.resolve(args.optString("book")) ?: return c.noBook(args.optString("book"))
        val st = Ledger.statement(book, c.txns.allOf(book.id), 0L, Long.MAX_VALUE)
        fun open(rows: List<DueRow>) = rows.filter { it.outstanding != 0L }.joinToString("\n") { "• ${it.party}: ${Money.format(it.outstanding)} (last: ${dayOf(it.lastTs)}, ${it.lastNote})" }.ifEmpty { "none" }
        return ToolResult(true, "\"${book.name}\"\nowed to the user (total ${Money.format(st.totalReceivable)}):\n${open(st.receivables)}\nthe user owes (total ${Money.format(st.totalPayable)}):\n${open(st.payables)}")
    }
}

class CreateBookTool(private val c: FinanceCtx) : Tool {
    override val name = "create_book"
    override val help = "Create a new book of accounts, for example for a shop. args: name, kind (personal or shop), opening_balance (cash in hand at the start, optional, default 0)"
    override val risk = Risk.MEDIUM
    override suspend fun execute(args: JSONObject): ToolResult {
        val n = args.optString("name").trim()
        if (n.isEmpty()) return ToolResult(false, "name is missing")
        if (c.books.allOnce().any { it.name.equals(n, ignoreCase = true) }) return ToolResult(false, "a book called \"$n\" already exists")
        val raw = args.opt("opening_balance")?.toString().orEmpty().trim()
        val opening = if (raw.isEmpty() || raw == "0") 0L else Money.parse(raw) ?: return ToolResult(false, "opening_balance is not a valid amount")
        val kind = if (args.optString("kind").trim().lowercase() == "shop") "shop" else "personal"
        val id = c.books.insert(Book(name = n.take(60), kind = kind, openingMinor = opening, createdAt = System.currentTimeMillis()))
        return ToolResult(true, "created book #$id \"$n\" ($kind) with opening cash ${Money.format(opening)}")
    }
}

class SetOpeningBalanceTool(private val c: FinanceCtx) : Tool {
    override val name = "set_opening_balance"
    override val help = "Set the cash in hand at the start of a book. args: amount, book (optional name)"
    override val risk = Risk.MEDIUM
    override suspend fun execute(args: JSONObject): ToolResult {
        val book = c.resolve(args.optString("book")) ?: return c.noBook(args.optString("book"))
        val raw = args.opt("amount")?.toString().orEmpty().trim()
        val minor = if (raw == "0") 0L else Money.parse(raw) ?: return ToolResult(false, "amount is not a valid number")
        c.books.update(book.copy(openingMinor = minor))
        return ToolResult(true, "opening cash of \"${book.name}\" is now ${Money.format(minor)}")
    }
}

class ListBooksTool(private val c: FinanceCtx) : Tool {
    override val name = "list_books"
    override val help = "List the books of accounts. args: none"
    override val risk = Risk.LOW
    override suspend fun execute(args: JSONObject): ToolResult {
        val lines = c.books.allOnce().map { b -> "#${b.id} ${b.name} (${b.kind}) · opening ${Money.format(b.openingMinor)} · cash now ${Money.format(c.cashNow(b))}" + if (b.id == c.activeBook()) " · open in the app" else "" }
        return ToolResult(true, lines.joinToString("\n").ifEmpty { "no books" })
    }
}

class FinanceReportTool(private val c: FinanceCtx) : Tool {
    override val name = "finance_report"
    override val help = "Make the professional accounts report of a book as a PDF and/or an Excel file (summary cards, income and expense by category, a weekly chart, dues, the full day book with running balance, insights). The files are built from the real entries, so use this for any accounts report instead of create_document. args: period (month, last_month, YYYY-MM; default month), book (optional name), formats (pdf and/or xlsx; default both), owner (optional name shown on the report)"
    override val risk = Risk.MEDIUM

    override suspend fun execute(args: JSONObject): ToolResult {
        val book = c.resolve(args.optString("book")) ?: return c.noBook(args.optString("book"))
        val period = args.optString("period").ifBlank { "month" }
        if (period.lowercase() in setOf("today", "week", "all")) return ToolResult(false, "reports are monthly: use month, last_month or YYYY-MM")
        val (from, to, label) = Finance.range(period, System.currentTimeMillis()) ?: return ToolResult(false, "period must be month, last_month or YYYY-MM")
        val st = Ledger.statement(book, c.txns.allOf(book.id), from, to)
        if (st.rows.isEmpty() && st.totalReceivable == 0L && st.totalPayable == 0L) return ToolResult(false, "there are no entries in \"${book.name}\" for $label, so no report was made")
        val arr = args.optJSONArray("formats")
        val wanted = (if (arr != null) (0 until arr.length()).map { arr.optString(it).lowercase() } else listOf("pdf", "xlsx")).filter { it in setOf("pdf", "xlsx") }.toSet().ifEmpty { setOf("pdf", "xlsx") }
        val files = FinanceReports.generate(c.appCtx, c.store, book, st, label, args.optString("owner").trim(), wanted, to)
        return ToolResult(true, "created: ${files.joinToString(", ")} (saved in the Documents tab). Tell the user the file names and the main numbers: income ${Money.format(st.income)}, expense ${Money.format(st.expense)}, profit ${Money.format(st.profit)}, closing cash ${Money.format(st.closingCash)}.")
    }
}

class DeleteTransactionTool(private val c: FinanceCtx) : Tool {
    override val name = "delete_transaction"
    override val help = "Delete one ledger entry. args: id (the number after # in finance_summary)"
    override val risk = Risk.HIGH
    override fun describe(args: JSONObject) = "হিসাবের এন্ট্রি #${args.optLong("id", -1)} মুছে ফেলা হবে"
    override suspend fun execute(args: JSONObject): ToolResult {
        val id = args.optLong("id", -1)
        val t = c.txns.byId(id) ?: return ToolResult(false, "no entry with id $id")
        c.txns.delete(id)
        return ToolResult(true, "deleted #$id (${Money.format(t.amountMinor)} · ${t.category})")
    }
}
