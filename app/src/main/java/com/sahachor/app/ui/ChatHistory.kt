package com.sahachor.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.sahachor.app.data.Conversation
import com.sahachor.app.data.Project
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun dayText(ms: Long) = SimpleDateFormat("d MMM", Locale.getDefault()).format(Date(ms))

/** Claude-style chat manager: new chat, all old chats, search through every message, and projects with standing instructions. */
@Composable
fun ChatHistoryDialog(vm: MainViewModel, onClose: () -> Unit) {
    val chats by vm.conversations.collectAsState()
    val projects by vm.projects.collectAsState()
    val hits by vm.searchHits.collectAsState()
    val activeId = vm.activeConversation.collectAsState().value?.id
    var query by remember { mutableStateOf("") }
    var tab by remember { mutableStateOf(0) } // 0 chats, 1 projects
    var openProject by remember { mutableStateOf<Project?>(null) }
    var editing by remember { mutableStateOf<Project?>(null) }
    var creating by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<Conversation?>(null) }
    var deleting by remember { mutableStateOf<Conversation?>(null) }
    LaunchedEffect(query) { vm.searchChats(query) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().padding(10.dp), shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("চ্যাট ও প্রজেক্ট", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = onClose) { Text("✕ বন্ধ") }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { vm.newChat(openProject?.id); onClose() }) { Text(if (openProject != null) "＋ এই প্রজেক্টে নতুন চ্যাট" else "＋ নতুন চ্যাট") }
                    OutlinedButton(onClick = { creating = true }) { Text("＋ প্রজেক্ট") }
                }
                OutlinedTextField(value = query, onValueChange = { query = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, placeholder = { Text("🔍 সব চ্যাটে খুঁজুন…") })
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(selected = tab == 0, onClick = { tab = 0 }, label = { Text("চ্যাট (${chats.size})") })
                    FilterChip(selected = tab == 1, onClick = { tab = 1; openProject = null }, label = { Text("প্রজেক্ট (${projects.size})") })
                }
                openProject?.let { p ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(10.dp)) {
                            Text("প্রজেক্ট: ${p.name}", style = MaterialTheme.typography.titleSmall)
                            if (p.instructions.isNotBlank()) Text(p.instructions.take(160), style = MaterialTheme.typography.bodySmall)
                            Row { TextButton(onClick = { editing = p }) { Text("সম্পাদনা") }; TextButton(onClick = { openProject = null }) { Text("সব চ্যাট দেখুন") } }
                        }
                    }
                }
                Box(Modifier.weight(1f)) {
                    if (query.trim().length >= 2) {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (hits.isEmpty()) item { Text("কিছু পাওয়া যায়নি।", style = MaterialTheme.typography.bodyMedium) }
                            items(hits) { h ->
                                GlassCard(Modifier.fillMaxWidth().clickable { vm.openConversation(h.conversationId); onClose() }) {
                                    Column(Modifier.padding(10.dp)) {
                                        Text(h.title, style = MaterialTheme.typography.titleSmall)
                                        Text("…${h.snippet}…", style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    } else if (tab == 1 && openProject == null) {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (projects.isEmpty()) item { Text("এখনো কোনো প্রজেক্ট নেই। প্রজেক্টে থাকা সব চ্যাটে আপনার দেওয়া নির্দেশনা (যেমন \"সবসময় আনুষ্ঠানিক ভাষায় লিখবে\") মেনে চলা হয়।", style = MaterialTheme.typography.bodyMedium) }
                            items(projects, key = { it.id }) { p ->
                                GlassCard(Modifier.fillMaxWidth().clickable { openProject = p; tab = 0 }) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text("📁 ${p.name}", style = MaterialTheme.typography.titleSmall)
                                        Text("${chats.count { it.projectId == p.id }}টি চ্যাট", style = MaterialTheme.typography.bodySmall)
                                        if (p.instructions.isNotBlank()) Text(p.instructions.take(100), style = MaterialTheme.typography.bodySmall)
                                    }
                                }
                            }
                        }
                    } else {
                        val shown = chats.filter { openProject == null || it.projectId == openProject?.id }
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            if (shown.isEmpty()) item { Text("কোনো চ্যাট নেই।", style = MaterialTheme.typography.bodyMedium) }
                            items(shown, key = { it.id }) { c ->
                                var menu by remember { mutableStateOf(false) }
                                GlassCard(Modifier.fillMaxWidth().clickable { vm.openConversation(c.id); onClose() }) {
                                    Row(Modifier.padding(start = 12.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(Modifier.weight(1f)) {
                                            Text((if (c.id == activeId) "● " else "") + c.title, style = MaterialTheme.typography.titleSmall, maxLines = 2)
                                            val pn = projects.firstOrNull { it.id == c.projectId }?.name
                                            Text(dayText(c.createdAt) + (pn?.let { " · 📁 $it" } ?: ""), style = MaterialTheme.typography.bodySmall)
                                        }
                                        Box {
                                            TextButton(onClick = { menu = true }) { Text("⋮") }
                                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                                DropdownMenuItem(text = { Text("নাম বদলান") }, onClick = { menu = false; renaming = c })
                                                if (c.projectId != null) DropdownMenuItem(text = { Text("প্রজেক্ট থেকে সরান") }, onClick = { menu = false; vm.moveChatToProject(c.id, null) })
                                                projects.filter { it.id != c.projectId }.forEach { p ->
                                                    DropdownMenuItem(text = { Text("📁 ${p.name}-এ রাখুন") }, onClick = { menu = false; vm.moveChatToProject(c.id, p.id) })
                                                }
                                                DropdownMenuItem(text = { Text("মুছুন") }, onClick = { menu = false; deleting = c })
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (creating || editing != null) {
        val p = editing
        var name by remember(p, creating) { mutableStateOf(p?.name ?: "") }
        var instr by remember(p, creating) { mutableStateOf(p?.instructions ?: "") }
        AlertDialog(
            onDismissRequest = { creating = false; editing = null },
            title = { Text(if (p == null) "নতুন প্রজেক্ট" else "প্রজেক্ট সম্পাদনা") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = name, onValueChange = { name = it }, singleLine = true, label = { Text("প্রজেক্টের নাম") })
                    OutlinedTextField(value = instr, onValueChange = { instr = it }, label = { Text("এজেন্টের জন্য নির্দেশনা (ঐচ্ছিক)") }, minLines = 3)
                    Text("এই প্রজেক্টের সব চ্যাটে এজেন্ট এই নির্দেশনা মেনে চলবে।", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { if (p == null) vm.createProject(name, instr) else vm.updateProject(p, name, instr); creating = false; editing = null }) { Text("সংরক্ষণ") } },
            dismissButton = {
                Row {
                    if (p != null) TextButton(onClick = { vm.deleteProject(p.id); creating = false; editing = null; openProject = null }) { Text("প্রজেক্ট মুছুন") }
                    TextButton(onClick = { creating = false; editing = null }) { Text("বাতিল") }
                }
            },
        )
    }
    renaming?.let { c ->
        var t by remember(c.id) { mutableStateOf(c.title) }
        AlertDialog(
            onDismissRequest = { renaming = null }, title = { Text("চ্যাটের নাম") },
            text = { OutlinedTextField(value = t, onValueChange = { t = it }, singleLine = true) },
            confirmButton = { TextButton(onClick = { vm.renameConversation(c.id, t); renaming = null }) { Text("সংরক্ষণ") } },
            dismissButton = { TextButton(onClick = { renaming = null }) { Text("বাতিল") } },
        )
    }
    deleting?.let { c ->
        AlertDialog(
            onDismissRequest = { deleting = null }, title = { Text("চ্যাট মুছবেন?") },
            text = { Text("\"${c.title}\" আর এর সব বার্তা মুছে যাবে। ফেরানো যাবে না।") },
            confirmButton = { TextButton(onClick = { vm.deleteConversation(c.id); deleting = null }) { Text("মুছুন") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("বাতিল") } },
        )
    }
}
