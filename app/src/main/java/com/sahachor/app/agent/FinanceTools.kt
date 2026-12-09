package com.sahachor.app.agent

import com.sahachor.app.data.Txn
import com.sahachor.app.data.TxnDao
import com.sahachor.app.finance.Finance
import com.sahachor.app.finance.Money
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun dayOf(ms: Long) = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))

class AddTransactionTool(private val dao: TxnDao) : Tool {
    override val name = "add_transaction"
    override val help = "Record money spent or received in the user's ledger. args: kind (expense or income), amount (taka, a number), category (for example খাবার, বাজার, যাতায়াত, বিল, বেতন), note (optional), date (optional, YYYY-MM-DD, default today). Never guess an amount: ask the user if it is missing"
    override val risk = Risk.MEDIUM

    override suspend fun execute(args: JSONObject): ToolResult {
        val minor = Money.parse(args.opt("amount")?.toString().orEmpty()) ?: return ToolResult(false, "amount is missing or not a positive number: ask the user")
        val kind = Finance.cleanKind(args.optString("kind"))
        val category = args.optString("category").trim().ifEmpty { "অন্যান্য" }.take(40)
        val note = args.optString("note").trim().take(120)
        val ts = args.optString("date").takeIf { it.isNotBlank() }?.let { Finance.parseDate(it) ?: return ToolResult(false, "date must look like 2026-12-08") } ?: System.currentTimeMillis()
        val id = dao.insert(Txn(ts = ts, kind = kind, amountMinor = minor, category = category, note = note))
        return ToolResult(true, "recorded #$id: ${if (kind == "income") "income" else "expense"} ${Money.format(minor)} · $category" + (if (note.isEmpty()) "" else " · $note") + " · ${dayOf(ts)}")
    }
}

class FinanceSummaryTool(private val dao: TxnDao) : Tool {
    override val name = "finance_summary"
    override val help = "Totals of income and expense with the biggest categories and the entries. args: period (today, week, month, or YYYY-MM; default month). Use it before writing any report, and never invent numbers"
    override val risk = Risk.LOW

    override suspend fun execute(args: JSONObject): ToolResult {
        val period = args.optString("period").trim().lowercase().ifEmpty { "month" }
        val now = System.currentTimeMillis()
        val (from, to, label) = when {
            period == "today" -> Triple(java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }.timeInMillis, now + 1, "আজ")
            period == "week" -> Triple(now - 7 * 86_400_000L, now + 1, "শেষ ৭ দিন")
            period == "month" -> Finance.monthRange(0).let { Triple(it.first, it.second, Finance.monthLabel(0)) }
            else -> Finance.rangeOfYearMonth(period)?.let { Triple(it.first, it.second, period) } ?: return ToolResult(false, "period must be today, week, month or YYYY-MM")
        }
        val list = dao.betweenOnce(from, to)
        if (list.isEmpty()) return ToolResult(true, "$label: no entries")
        val s = Finance.summarize(list.map { it.kind }, list.map { it.amountMinor }, list.map { it.category })
        val sb = StringBuilder("$label: income ${Money.format(s.income)}, expense ${Money.format(s.expense)}, balance ${Money.format(s.balance)}, ${list.size} entries\n")
        if (s.byCategory.isNotEmpty()) sb.append("expense by category: ").append(s.byCategory.joinToString("; ") { "${it.first} ${Money.format(it.second)}" }).append('\n')
        list.take(40).forEach { sb.append("#${it.id} ${dayOf(it.ts)} ${if (it.kind == "income") "+" else "-"}${Money.format(it.amountMinor)} ${it.category}${if (it.note.isEmpty()) "" else " · " + it.note}\n") }
        return ToolResult(true, sb.toString().trim())
    }
}

class DeleteTransactionTool(private val dao: TxnDao) : Tool {
    override val name = "delete_transaction"
    override val help = "Delete one ledger entry. args: id (the number after # in finance_summary)"
    override val risk = Risk.HIGH
    override fun describe(args: JSONObject) = "হিসাবের এন্ট্রি #${args.optLong("id", -1)} মুছে ফেলা হবে"
    override suspend fun execute(args: JSONObject): ToolResult {
        val id = args.optLong("id", -1)
        val t = dao.byId(id) ?: return ToolResult(false, "no entry with id $id")
        dao.delete(id)
        return ToolResult(true, "deleted #$id (${Money.format(t.amountMinor)} · ${t.category})")
    }
}
