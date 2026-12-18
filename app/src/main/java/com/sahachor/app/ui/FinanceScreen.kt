package com.sahachor.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.sahachor.app.data.Txn
import com.sahachor.app.finance.Finance
import com.sahachor.app.finance.Kinds
import com.sahachor.app.finance.Money
import com.sahachor.app.i18n.Translator
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val gain = Color(0xFF3DDC97)
private val spend = Color(0xFFFF6B8A)
private val due = Color(0xFFFFB84D)

@Composable
private fun Kpi(title: String, value: String, color: Color, modifier: Modifier) {
    GlassCard(modifier) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.bodySmall)
            Text(value, color = color, style = MaterialTheme.typography.titleLarge, maxLines = 1)
        }
    }
}

/** The books of accounts (personal, a shop, ...): cash book with running balance, profit and loss, dues, and professional PDF / Excel reports. Tell the agent in chat and it records too. */
@Composable
fun FinanceScreen(vm: MainViewModel) {
    val st by vm.statement.collectAsState()
    val books by vm.books.collectAsState()
    val activeId by vm.activeBook.collectAsState()
    val offset by vm.financeOffset.collectAsState()
    val reportMsg by vm.reportMessage.collectAsState()
    val scope = rememberCoroutineScope()
    val book = books.firstOrNull { it.id == activeId } ?: books.firstOrNull()
    val bookKind = book?.kind ?: "personal"
    var showForm by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf(Kinds.INCOME) }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var party by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Txn?>(null) }
    var catMenu by remember { mutableStateOf(false) }
    var bookMenu by remember { mutableStateOf(false) }
    var newBook by remember { mutableStateOf(false) }
    var editOpening by remember { mutableStateOf(false) }
    val day = remember(Locale.getDefault()) { SimpleDateFormat("d MMM", Locale.getDefault()) }
    LaunchedEffect(reportMsg) { if (reportMsg?.startsWith("✅") == true || reportMsg?.startsWith("রিপোর্ট বানানো যায়নি") == true) { kotlinx.coroutines.delay(12000); vm.clearReportMessage() } }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text((if (bookKind == "shop") "🏪 " else "🏠 ") + (book?.name ?: ""), style = MaterialTheme.typography.titleSmall, maxLines = 1)
                        Text("নগদ হাতে: ${Money.format(st?.closingCash ?: 0L)}", style = MaterialTheme.typography.bodySmall)
                    }
                    Box {
                        OutlinedButton(onClick = { bookMenu = true }) { Text("খাতা ▾") }
                        DropdownMenu(expanded = bookMenu, onDismissRequest = { bookMenu = false }) {
                            books.forEach { b -> DropdownMenuItem(text = { Text((if (b.kind == "shop") "🏪 " else "🏠 ") + b.name) }, onClick = { bookMenu = false; vm.selectBook(b.id) }) }
                            DropdownMenuItem(text = { Text("＋ নতুন খাতা (দোকান/ব্যবসা)") }, onClick = { bookMenu = false; newBook = true })
                        }
                    }
                    TextButton(onClick = { editOpening = true }) { Text("✎") }
                }
            }
        }
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.selectFinanceMonth(offset - 1) }) { Text("◀") }
                val mp = Finance.monthParts(offset)
                Text(Translator.tr(mp.first) + " " + mp.second, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(enabled = offset < 0, onClick = { vm.selectFinanceMonth(offset + 1) }) { Text("▶") }
            }
        }
        st?.let { s ->
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Kpi("মোট আয় (বিক্রয়সহ)", Money.format(s.income), gain, Modifier.weight(1f))
                        Kpi("মোট ব্যয়", Money.format(s.expense), spend, Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Kpi(if (s.profit >= 0) "মুনাফা" else "ক্ষতি", Money.format(kotlin.math.abs(s.profit)), if (s.profit >= 0) gain else spend, Modifier.weight(1f))
                        Kpi("শেষ নগদ স্থিতি", (if (s.closingCash < 0) "-" else "") + Money.format(kotlin.math.abs(s.closingCash)), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                    }
                }
            }
            if (s.expenseByCategory.isNotEmpty()) item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("টাকা কোথায় গেল", style = MaterialTheme.typography.titleSmall)
                        val top = s.expenseByCategory.maxOf { it.second }.coerceAtLeast(1L)
                        s.expenseByCategory.take(6).forEach { (name, v) ->
                            Column {
                                Row { Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); Text("${Money.format(v)} · ${(v * 100 / s.expense.coerceAtLeast(1L))}%", style = MaterialTheme.typography.bodySmall) }
                                Box(Modifier.fillMaxWidth().height(8.dp).clip(MaterialTheme.shapes.small).background(Color(0x22FFFFFF))) {
                                    Box(Modifier.fillMaxWidth((v.toFloat() / top).coerceIn(0.02f, 1f)).height(8.dp).clip(MaterialTheme.shapes.small).background(MaterialTheme.colorScheme.primary))
                                }
                            }
                        }
                    }
                }
            }
            if (s.receivables.any { it.outstanding != 0L } || s.payables.any { it.outstanding != 0L }) item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("দেনা-পাওনা (এখন পর্যন্ত বকেয়া)", style = MaterialTheme.typography.titleSmall)
                        Text("পাবো (মোট ${Money.format(s.totalReceivable)})", color = gain, style = MaterialTheme.typography.bodyMedium)
                        s.receivables.filter { it.outstanding != 0L }.take(8).forEach { d -> Row { Text(d.party, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); Text(Money.format(d.outstanding), style = MaterialTheme.typography.bodySmall) } }
                        Text("দেবো (মোট ${Money.format(s.totalPayable)})", color = due, style = MaterialTheme.typography.bodyMedium)
                        s.payables.filter { it.outstanding != 0L }.take(8).forEach { d -> Row { Text(d.party, Modifier.weight(1f), style = MaterialTheme.typography.bodySmall); Text(Money.format(d.outstanding), style = MaterialTheme.typography.bodySmall) } }
                    }
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showForm = !showForm }) { Text(if (showForm) "বন্ধ করুন" else "＋ নতুন লেনদেন") }
                OutlinedButton(enabled = st?.rows?.isNotEmpty() == true, onClick = { vm.generateReport(setOf("pdf")) }) { Text("📄 PDF রিপোর্ট") }
                OutlinedButton(enabled = st?.rows?.isNotEmpty() == true, onClick = { vm.generateReport(setOf("xlsx")) }) { Text("📊 Excel") }
            }
        }
        reportMsg?.let { m -> item { Text(m, style = MaterialTheme.typography.bodyMedium) } }
        if (showForm) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Kinds.all.forEach { k -> FilterChip(selected = kind == k, onClick = { kind = k; category = "" }, label = { Text(Kinds.label(k)) }) }
                    }
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("টাকা") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    if (Kinds.needsParty(kind)) OutlinedTextField(value = party, onValueChange = { party = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("কার সাথে (নাম / দোকান)") })
                    if (kind == Kinds.INCOME || kind == Kinds.EXPENSE) Box {
                        OutlinedButton(onClick = { catMenu = true }) { Text((category.ifBlank { "ক্যাটাগরি বাছুন" }) + "  ▾") }
                        DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                            (if (kind == Kinds.INCOME) Finance.incomeCategoriesFor(bookKind) else Finance.expenseCategoriesFor(bookKind)).forEach { c ->
                                DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("নোট (ঐচ্ছিক)") })
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = {
                        scope.launch {
                            val e = vm.addTxn(kind, amount, category, party, note)
                            error = e
                            if (e == null) { amount = ""; note = ""; party = ""; showForm = false }
                        }
                    }) { Text("সংরক্ষণ") }
                }
            }
        }
        if (st?.rows?.isEmpty() != false) item { Text("এই মাসে এখনো কোনো লেনদেন নেই। চ্যাটে একসাথে অনেকগুলো বললেও হয়: \"আজ ইনকাম ১০০০০, খরচ ৫০০, রহিমকে ধার দিলাম ২০০০\"। মাসের শেষে /hisab লিখলে পেশাদার PDF ও Excel রিপোর্ট বানিয়ে দেবে।", style = MaterialTheme.typography.bodyMedium) }
        st?.let { s ->
            items(s.rows.asReversed(), key = { it.txn.id }) { r ->
                val t = r.txn
                val cash = Kinds.cash(t.kind)
                GlassCard(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(Kinds.label(t.kind) + " · " + t.category + if (t.party.isNotBlank()) " · ${t.party}" else "", style = MaterialTheme.typography.titleSmall, maxLines = 2)
                            Text(day.format(Date(t.ts)) + (if (t.note.isNotBlank()) " · ${t.note}" else "") + "  →  " + Money.format(r.balance), style = MaterialTheme.typography.bodySmall)
                        }
                        Text((if (cash > 0) "+" else if (cash < 0) "-" else "") + Money.format(t.amountMinor), color = if (cash > 0) gain else if (cash < 0) spend else due, style = MaterialTheme.typography.titleSmall)
                        TextButton(onClick = { deleting = t }) { Text("✕") }
                    }
                }
            }
        }
    }

    deleting?.let { t ->
        AlertDialog(
            onDismissRequest = { deleting = null }, title = { Text("এন্ট্রি মুছবেন?") },
            text = { Text("${t.category}: ${Money.format(t.amountMinor)}") },
            confirmButton = { TextButton(onClick = { vm.deleteTxn(t.id); deleting = null }) { Text("মুছুন") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("বাতিল") } },
        )
    }
    if (newBook) {
        var name by remember { mutableStateOf("") }
        var bk by remember { mutableStateOf("shop") }
        var opening by remember { mutableStateOf("") }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { newBook = false }, title = { Text("নতুন খাতা") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("খাতার নাম (যেমন: আমার দোকান)") })
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = bk == "shop", onClick = { bk = "shop" }, label = { Text("দোকান / ব্যবসা") })
                        FilterChip(selected = bk == "personal", onClick = { bk = "personal" }, label = { Text("ব্যক্তিগত") })
                    }
                    OutlinedTextField(value = opening, onValueChange = { opening = it }, singleLine = true, label = { Text("শুরুর নগদ টাকা (ঐচ্ছিক)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { scope.launch { val e = vm.createBook(name, bk, opening); err = e; if (e == null) newBook = false } }) { Text("তৈরি করুন") } },
            dismissButton = { TextButton(onClick = { newBook = false }) { Text("বাতিল") } },
        )
    }
    if (editOpening && book != null) {
        var opening by remember(book.id) { mutableStateOf(if (book.openingMinor == 0L) "" else (book.openingMinor / 100.0).toString().removeSuffix(".0")) }
        var err by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { editOpening = false }, title = { Text("শুরুর নগদ টাকা") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("এই খাতা শুরুর সময় হাতে কত নগদ ছিল। এটা থেকেই ক্রমপুঞ্জিত স্থিতি হিসাব হয়।", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(value = opening, onValueChange = { opening = it }, singleLine = true, label = { Text("টাকা") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    err?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton = { TextButton(onClick = { scope.launch { val e = vm.setOpening(book.id, opening); err = e; if (e == null) editOpening = false } }) { Text("সংরক্ষণ") } },
            dismissButton = { TextButton(onClick = { editOpening = false }) { Text("বাতিল") } },
        )
    }
}
