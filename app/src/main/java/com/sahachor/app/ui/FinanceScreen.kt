package com.sahachor.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.sahachor.app.finance.Money
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val gain = Color(0xFF3DDC97)
private val spend = Color(0xFFFF6B8A)

/** Income and expense ledger: this month's totals, where the money went, and the entries. Say it in chat and the agent records it too. */
@Composable
fun FinanceScreen(vm: MainViewModel) {
    val txns by vm.txns.collectAsState()
    val offset by vm.financeOffset.collectAsState()
    val scope = rememberCoroutineScope()
    var showForm by remember { mutableStateOf(false) }
    var kind by remember { mutableStateOf("expense") }
    var amount by remember { mutableStateOf("") }
    var category by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var deleting by remember { mutableStateOf<Txn?>(null) }
    var catMenu by remember { mutableStateOf(false) }
    val s = remember(txns) { Finance.summarize(txns.map { it.kind }, txns.map { it.amountMinor }, txns.map { it.category }) }
    val day = remember { SimpleDateFormat("d MMM", Locale.getDefault()) }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(onClick = { vm.selectFinanceMonth(offset - 1) }) { Text("◀") }
                val mp = Finance.monthParts(offset)
                Text(com.sahachor.app.i18n.Translator.tr(mp.first) + " " + mp.second, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                TextButton(enabled = offset < 0, onClick = { vm.selectFinanceMonth(offset + 1) }) { Text("▶") }
            }
        }
        item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row { Text("আয়", Modifier.weight(1f)); Text(Money.format(s.income), color = gain, style = MaterialTheme.typography.titleMedium) }
                    Row { Text("খরচ", Modifier.weight(1f)); Text(Money.format(s.expense), color = spend, style = MaterialTheme.typography.titleMedium) }
                    Row { Text("ব্যালেন্স", Modifier.weight(1f)); Text((if (s.balance < 0) "-" else "") + Money.format(kotlin.math.abs(s.balance)), color = if (s.balance < 0) spend else gain, style = MaterialTheme.typography.titleMedium) }
                }
            }
        }
        if (s.byCategory.isNotEmpty()) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("টাকা কোথায় গেল", style = MaterialTheme.typography.titleSmall)
                    val top = s.byCategory.maxOf { it.second }.coerceAtLeast(1L)
                    s.byCategory.take(6).forEach { (name, v) ->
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
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showForm = !showForm }) { Text(if (showForm) "বন্ধ করুন" else "＋ নতুন লেনদেন") }
            }
        }
        if (showForm) item {
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(selected = kind == "expense", onClick = { kind = "expense" }, label = { Text("খরচ") })
                        FilterChip(selected = kind == "income", onClick = { kind = "income" }, label = { Text("আয়") })
                    }
                    OutlinedTextField(value = amount, onValueChange = { amount = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("টাকা") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                    Box {
                        OutlinedButton(onClick = { catMenu = true }) { Text((category.ifBlank { "ক্যাটাগরি বাছুন" }) + "  ▾") }
                        DropdownMenu(expanded = catMenu, onDismissRequest = { catMenu = false }) {
                            (if (kind == "income") Finance.incomeCategories else Finance.expenseCategories).forEach { c ->
                                DropdownMenuItem(text = { Text(c) }, onClick = { category = c; catMenu = false })
                            }
                        }
                    }
                    OutlinedTextField(value = note, onValueChange = { note = it }, singleLine = true, modifier = Modifier.fillMaxWidth(), label = { Text("নোট (ঐচ্ছিক)") })
                    error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
                    Button(onClick = {
                        scope.launch {
                            val e = vm.addTxn(kind, amount, category, note)
                            error = e
                            if (e == null) { amount = ""; note = ""; showForm = false }
                        }
                    }) { Text("সংরক্ষণ") }
                }
            }
        }
        if (txns.isEmpty()) item { Text("এই মাসে এখনো কোনো লেনদেন নেই। চ্যাটে বললেও হয়: \"আজ বাজারে ৫৫০ টাকা খরচ হলো\"। মাসের শেষে /hisab লিখলে PDF ও Excel রিপোর্ট বানিয়ে দেবে।", style = MaterialTheme.typography.bodyMedium) }
        items(txns, key = { it.id }) { t ->
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(t.category + if (t.note.isNotBlank()) " · ${t.note}" else "", style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        Text(day.format(Date(t.ts)), style = MaterialTheme.typography.bodySmall)
                    }
                    Text((if (t.kind == "income") "+" else "-") + Money.format(t.amountMinor), color = if (t.kind == "income") gain else spend, style = MaterialTheme.typography.titleSmall)
                    TextButton(onClick = { deleting = t }) { Text("✕") }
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
}
