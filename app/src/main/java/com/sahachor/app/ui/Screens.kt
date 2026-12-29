package com.sahachor.app.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import android.Manifest
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.layout.size
import android.content.Intent
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import com.sahachor.app.chat.AttachmentFormat
import com.sahachor.app.google.GoogleAuth
import com.sahachor.app.voice.VoiceInput
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.sahachor.app.R
import com.sahachor.app.llm.NetCheck
import com.sahachor.app.llm.ProviderType
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun fmtTime(ms: Long) = SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(ms))

@Composable
fun OnboardingScreen(vm: MainViewModel, onDone: () -> Unit) {
    val s by vm.setup.collectAsState()
    var text by remember { mutableStateOf("") }
    var chosen by remember { mutableStateOf(ProviderType.GEMINI) }
    var report by remember { mutableStateOf<String?>(null) }
    var testing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val uri = LocalUriHandler.current
    val clip = LocalClipboardManager.current

    LaunchedEffect(s.connected) { if (s.connected) onDone() }

    Column(Modifier.fillMaxSize().imePadding().verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(painterResource(R.drawable.life_easy_logo), contentDescription = null, modifier = Modifier.size(56.dp))
            Spacer(Modifier.width(10.dp))
            Column {
                Text("LIFE EASY", style = MaterialTheme.typography.titleMedium)
                Text("AI যুক্ত করুন", style = MaterialTheme.typography.headlineSmall)
            }
        }
        Text("সহচর আপনার নিজের API কী দিয়ে কাজ করে। কীটি শুধু এই ফোনে এনক্রিপ্ট হয়ে থাকে। সবচেয়ে সহজ পথ: Google Gemini (ফ্রি)।")
        Text("১. প্রোভাইডার বেছে নিন", style = MaterialTheme.typography.titleSmall)
        ProviderType.values().forEach { p ->
            FilterChip(selected = chosen == p, onClick = { chosen = p }, label = { Text("${p.label} · ${p.note}") })
        }
        Text("২. কী তৈরি করুন", style = MaterialTheme.typography.titleSmall)
        Text("নিচের বোতামে ট্যাপ করুন, সাইটে লগইন করে \"Create API key\" চাপুন, তারপর কী-টি কপি করুন।")
        OutlinedButton(onClick = { runCatching { uri.openUri(chosen.keyPageUrl) } }) { Text("${chosen.label}-এর কী পেজ খুলুন") }
        Text("৩. এখানে পেস্ট করুন", style = MaterialTheme.typography.titleSmall)
        OutlinedTextField(
            value = text, onValueChange = { text = it }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            label = { Text("API কী") }, visualTransformation = PasswordVisualTransformation(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedButton(onClick = { clip.getText()?.text?.let { text = it } }) { Text("ক্লিপবোর্ড থেকে পেস্ট") }
            Button(enabled = text.isNotBlank() && !s.busy, onClick = { vm.connect(text, chosen) }) { Text("যাচাই ও সংযুক্ত") }
        }
        if (s.busy) Row(verticalAlignment = Alignment.CenterVertically) { CircularProgressIndicator(Modifier.size(20.dp)); Spacer(Modifier.width(10.dp)); Text("যাচাই করা হচ্ছে…") }
        SelectionContainer {
            Column {
                s.errorMessage?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                s.errorFix?.let { Text(it) }
            }
        }
        OutlinedButton(enabled = !testing, onClick = { testing = true; scope.launch { report = NetCheck.run(text, chosen); testing = false } }) { Text(if (testing) "পরীক্ষা চলছে…" else "নেটওয়ার্ক পরীক্ষা") }
        report?.let { r ->
            SelectionContainer { Text(r, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = { clip.setText(AnnotatedString(r)) }) { Text("ফলাফল কপি করুন") }
        }
        TextButton(onClick = onDone) { Text("পরে করব") }
    }
}

@Composable
fun ChatScreen(vm: MainViewModel, onAddKey: () -> Unit, onOpenHome: (Int) -> Unit = {}) {
    val state by vm.chat.collectAsState()
    var input by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    val heroMode by vm.settings.heroMode.collectAsState()
    var heroPref by rememberSaveable { mutableIntStateOf(1) } // 1 open, 2 closed: open at the start, closes while typing or waiting
    LaunchedEffect(state.sending) { if (state.sending) heroPref = 2 }
    LaunchedEffect(state.messages.isEmpty()) { if (state.messages.isEmpty()) heroPref = 1 }
    val heroOpen = heroPref == 1 && heroMode != "off"
    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
    val suggestions = listOf("📋 আজকের কাজ কী কী বাকি?", "💰 এই মাসের হিসাবের সারাংশ দাও", "📰 নজরদারির সাইটে নতুন কী এলো?", "✉️ একটা ছুটির আবেদন লিখে দাও", "⏰ কাল সকাল ৯টায় রিমাইন্ডার দাও")
    val voiceCtx = LocalContext.current
    val voice = remember { VoiceInput(voiceCtx) }
    DisposableEffect(Unit) { onDispose { voice.cancel() } }
    var listening by remember { mutableStateOf(false) }
    var voiceNote by remember { mutableStateOf<String?>(null) }
    val voiceAuto by vm.settings.voiceAutoSend.collectAsState()
    val speakOn by vm.settings.speakReplies.collectAsState()
    val speaking by vm.speaking.collectAsState()
    val voiceSetting by vm.settings.voiceLang.collectAsState()
    val appLang by vm.settings.language.collectAsState()
    val voiceLang = com.sahachor.app.i18n.Languages.voiceTag(voiceSetting, appLang)
    val activeConv by vm.activeConversation.collectAsState()
    val projects by vm.projects.collectAsState()
    var showHistory by remember { mutableStateOf(false) }
    val attachPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris -> if (uris.isNotEmpty()) vm.addAttachments(uris) }
    fun startVoice() {
        voiceNote = null
        listening = true
        voice.start(
            voiceLang,
            onText = { t -> input = t },
            onFinalText = { t ->
                val busy = vm.chat.value.sending || vm.chat.value.pending != null
                if (voiceAuto && !busy) { vm.send(t); input = "" } else { input = t }
            },
            onProblem = { m -> voiceNote = m },
            onStopped = { listening = false },
        )
    }
    val micPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) startVoice() else voiceNote = "মাইক্রোফোনের অনুমতি ছাড়া ভয়েস চলবে না।"
    }
    fun onMicClick() {
        if (listening) {
            voice.stop(); listening = false
        } else if (!voice.available()) {
            voiceNote = "এই ফোনে ভয়েস চেনার সেবা পাওয়া যায়নি। Google অ্যাপ আপডেট করুন।"
        } else if (voiceCtx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
            startVoice()
        } else {
            micPermission.launch(Manifest.permission.RECORD_AUDIO)
        }
    }

    LaunchedEffect(state.messages.size, state.sending) { if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.size - 1) }

    Column(Modifier.fillMaxSize().imePadding()) {
        HomeHero(vm, heroOpen, onToggle = { heroPref = if (heroOpen) 2 else 1 }, onOpenHome = onOpenHome)
        Surface(color = androidx.compose.ui.graphics.Color.Transparent, modifier = Modifier.fillMaxWidth()) {
            Row(Modifier.padding(horizontal = 12.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                if (!heroOpen) { AiAvatar(active = state.sending, size = 56.dp); Spacer(Modifier.width(8.dp)) }
                Column(Modifier.weight(1f)) {
                    Text(activeConv?.title ?: "চ্যাট", style = MaterialTheme.typography.titleSmall, maxLines = 1)
                    val pn = projects.firstOrNull { it.id == activeConv?.projectId }?.name
                    Text((if (state.hasProvider) "AI সংযুক্ত (${state.keys}টি কী)" else "AI যুক্ত নেই") + (pn?.let { " · 📁 $it" } ?: "") + " · /help", style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                if (speakOn && speaking) TextButton(onClick = { vm.stopSpeaking() }) { Text("🔇 থামান") }
                if (!heroOpen && heroMode != "off") TextButton(onClick = { heroPref = 1 }) { Text("▾") }
                TextButton(onClick = { showHistory = true }) { Text("🗂") }
                TextButton(onClick = { vm.newChat() }) { Text("＋") }
                if (!state.hasProvider) TextButton(onClick = onAddKey) { Text("কী যোগ করুন") }
            }
        }
        if (!state.dbReady) Text("সতর্কতা: এনক্রিপ্টেড ডেটাবেস খোলা যায়নি; চ্যাট, কাজ ও স্মৃতি সংরক্ষণ হবে না।", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error)
        LazyColumn(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 12.dp), state = listState, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (state.messages.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("আজ কী করতে পারি?", style = MaterialTheme.typography.titleMedium)
                    suggestions.forEach { sg -> AssistChip(onClick = { vm.send(sg) }, label = { Text(sg) }, modifier = Modifier.fillMaxWidth()) }
                }
            }
            items(state.messages) { m ->
                val mine = m.role == "user"
                Box(Modifier.fillMaxWidth(), contentAlignment = if (mine) Alignment.CenterEnd else Alignment.CenterStart) {
                    Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
                    Surface(shape = MaterialTheme.shapes.large, color = if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surfaceVariant, border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (mine) 0.7f else 0.35f))) {
                        SelectionContainer { if (mine) RawText(AttachmentFormat.display(m.content) { com.sahachor.app.i18n.Translator.tr(it) }, Modifier.padding(12.dp).widthIn(max = 320.dp)) else MarkdownText(m.content, Modifier.padding(12.dp).widthIn(max = 320.dp)) }
                    }
                    if (!mine) Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                        MsgAction("📋 কপি") { clipboard.setText(androidx.compose.ui.text.AnnotatedString(m.content)) }
                        MsgAction("↗ শেয়ার") {
                            val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, m.content)
                            runCatching { voiceCtx.startActivity(Intent.createChooser(send, null)) }
                        }
                    }
                    }
                }
            }
        }
        if (state.sending) ThinkingIndicator(state.status ?: "ভাবছি…", state.elapsedSec) { vm.stop() }
        state.error?.let { SelectionContainer { Text("${it.message} ${it.fix}", Modifier.padding(12.dp), color = MaterialTheme.colorScheme.error) } }
        state.notice?.let { n -> SelectionContainer { Text(n, Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.bodySmall) } }
        state.pending?.let { p ->
            GlassCard(Modifier.fillMaxWidth().padding(8.dp)) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("নিশ্চিত করুন", style = MaterialTheme.typography.titleSmall)
                    Text(p.summary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { vm.confirm(true) }) { Text("হ্যাঁ, করুন") }
                        OutlinedButton(onClick = { vm.confirm(false) }) { Text("বাতিল") }
                    }
                }
            }
        }
        if (listening) Text("🎤 শুনছি… বলুন ({#}) · শেষ হলে ⏹ চাপুন".replace("{#}", com.sahachor.app.i18n.Languages.nativeOfTag(voiceLang)), Modifier.padding(horizontal = 12.dp), style = MaterialTheme.typography.bodySmall)
        voiceNote?.let { Text(it, Modifier.padding(horizontal = 12.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        if (state.attachments.isNotEmpty()) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            state.attachments.forEachIndexed { i, n -> FilterChip(selected = true, onClick = { vm.removeAttachment(i) }, label = { Text("📎 ${n.take(24)} ✕") }) }
        }
        Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = input, onValueChange = { input = it },
                modifier = Modifier.weight(1f).onFocusChanged { if (it.isFocused) heroPref = 2 },
                shape = RoundedCornerShape(26.dp), maxLines = 5,
                placeholder = { Text("লিখুন, 🎤 বলুন বা 📎 ফাইল দিন…") },
                leadingIcon = { TextButton(onClick = { attachPicker.launch("*/*") }) { Text("📎") } },
                trailingIcon = { TextButton(onClick = { onMicClick() }) { Text(if (listening) "⏹" else "🎤") } },
            )
            Spacer(Modifier.width(8.dp))
            Button(
                enabled = (input.isNotBlank() || state.attachments.isNotEmpty()) && !state.sending && state.pending == null,
                onClick = { vm.send(input); input = "" },
                shape = CircleShape, contentPadding = PaddingValues(0.dp), modifier = Modifier.size(52.dp),
            ) { Text(if (state.sending) "…" else "➤", style = MaterialTheme.typography.titleLarge) }
        }
    }
    if (showHistory) ChatHistoryDialog(vm) { showHistory = false }
    state.secretText?.let { _ ->
        AlertDialog(
            onDismissRequest = { vm.dismissSecret() },
            title = { Text("⚠ এটা গোপন তথ্য মনে হচ্ছে") },
            text = { Text("পাসওয়ার্ড, পিন বা কার্ড নম্বর AI-এর সার্ভারে পাঠালে তৃতীয় পক্ষের কাছে চলে যায় এবং চ্যাটের ইতিহাসেও থেকে যায়। শুধু এই ফোনের এনক্রিপ্টেড ভল্টে নোট হিসেবে রাখাই নিরাপদ।") },
            confirmButton = { TextButton(onClick = { vm.saveSecretToVault() }) { Text("🔒 ভল্ট নোটে রাখুন") } },
            dismissButton = {
                Row {
                    TextButton(onClick = { vm.sendSecretAnyway() }) { Text("তবুও AI-কে পাঠান") }
                    TextButton(onClick = { vm.dismissSecret() }) { Text("বাতিল") }
                }
            },
        )
    }
}

@Composable
fun TasksScreen(vm: MainViewModel) {
    val tasks by vm.tasks.collectAsState()
    if (tasks.isEmpty()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("কোনো কাজ নেই। চ্যাটে বলুন: \"কাল সকাল ৯টায় মনে করিয়ে দাও…\"") }; return }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items(tasks, key = { it.id }) { t ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = t.done, onCheckedChange = { vm.toggleTask(t) })
                Column(Modifier.weight(1f)) {
                    Text(t.title)
                    t.dueAt?.let { Text(fmtTime(it), style = MaterialTheme.typography.bodySmall) }
                }
            }
        }
    }
}

@Composable
fun MemoryScreen(vm: MainViewModel) {
    val mem by vm.memories.collectAsState()
    if (mem.isEmpty()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("এখনো কিছু মনে রাখা হয়নি। বলুন: \"মনে রেখো, আমি …\"") }; return }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(mem, key = { it.id }) { m ->
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) { Text("${m.key} (${m.type})", style = MaterialTheme.typography.titleSmall); Text(m.value) }
                    TextButton(onClick = { vm.deleteMemory(m.id) }) { Text("মুছুন") }
                }
            }
        }
    }
}

/** Which Google app suits a file type (package, label). Falls back to the system chooser when the app is not installed. */
private fun googleApp(name: String): Pair<String, String>? = when (name.substringAfterLast('.').lowercase()) {
    "xlsx", "ods", "csv" -> "com.google.android.apps.docs.editors.sheets" to "Google Sheets"
    "docx", "odt" -> "com.google.android.apps.docs.editors.docs" to "Google Docs"
    "pptx" -> "com.google.android.apps.docs.editors.slides" to "Google Slides"
    else -> null
}

private fun mimeOf(name: String) = when (name.substringAfterLast('.').lowercase()) {
    "pdf" -> "application/pdf"
    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
    "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
    "odt" -> "application/vnd.oasis.opendocument.text"
    "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
    "csv" -> "text/csv"
    "zip" -> "application/zip"
    else -> "*/*"
}

@Composable
fun DocumentsScreen(vm: MainViewModel) {
    val docs by vm.documents.collectAsState()
    val ctx = LocalContext.current
    LaunchedEffect(Unit) { vm.refreshDocuments() }
    val driveMsg by vm.driveMessage.collectAsState()
    var pendingDrive by remember { mutableStateOf<String?>(null) }
    val activity = ctx as? android.app.Activity
    val consent = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { r ->
        val name = pendingDrive
        val token = if (activity != null && r.resultCode == android.app.Activity.RESULT_OK) GoogleAuth.tokenFromResult(activity, r.data) else null
        if (name != null && token != null) vm.uploadToDrive(name, token) else vm.setDriveMessage("Google-এর অনুমতি দেওয়া হয়নি।")
    }
    fun sendToDrive(name: String) {
        val a = activity ?: return
        pendingDrive = name
        vm.setDriveMessage("Google-এর সাথে যোগাযোগ করছি…")
        GoogleAuth.authorize(a, onToken = { vm.uploadToDrive(name, it) }, onNeedsUi = { sender -> consent.launch(IntentSenderRequest.Builder(sender).build()) }, onError = { vm.setDriveMessage(it) })
    }
    if (docs.isEmpty()) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("কোনো ফাইল নেই। চ্যাটে বলুন: \"/meeting …\" বা \"এই তথ্যগুলো দিয়ে একটা PDF বানাও\"") }; return }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        driveMsg?.let { m ->
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text(m.text)
                        m.link?.let { link -> TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(link))) } }) { Text("Google-এ খুলুন") } }
                    }
                }
            }
        }
        item { OutlinedButton(onClick = { vm.zipAll() }) { Text("সব ফাইল ZIP করুন") } }
        items(docs, key = { it.name }) { d ->
            var menu by remember { mutableStateOf(false) }
            val icon = when (d.name.substringAfterLast('.').lowercase()) { "pdf" -> "📕"; "docx", "odt" -> "📘"; "xlsx", "ods", "csv" -> "📗"; "pptx" -> "📙"; "zip" -> "🗜"; else -> "📄" }
            GlassCard(Modifier.fillMaxWidth()) {
                Row(Modifier.padding(start = 12.dp, top = 8.dp, bottom = 8.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(icon, style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(d.name.substringBeforeLast('.').replace('_', ' '), style = MaterialTheme.typography.titleSmall, maxLines = 2)
                        Text("${d.name.substringAfterLast('.').uppercase()} · ${d.sizeKb} KB · ${fmtTime(d.modified)}", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = {
                        vm.uriFor(d.name)?.let { uri ->
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(d.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)) }
                        }
                    }) { Text("খুলুন") }
                    Box {
                        TextButton(onClick = { menu = true }) { Text("⋮") }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(text = { Text("শেয়ার") }, onClick = {
                                menu = false
                                vm.uriFor(d.name)?.let { uri ->
                                    val send = Intent(Intent.ACTION_SEND).setType(mimeOf(d.name)).putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                    runCatching { ctx.startActivity(Intent.createChooser(send, "শেয়ার করুন")) }
                                }
                            })
                            googleApp(d.name)?.let { (pkg, label) ->
                                DropdownMenuItem(text = { Text("$label-এ খুলুন") }, onClick = {
                                    menu = false
                                    vm.uriFor(d.name)?.let { uri ->
                                        val view = Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeOf(d.name)).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                        if (runCatching { ctx.startActivity(Intent(view).setPackage(pkg)) }.isFailure) runCatching { ctx.startActivity(Intent.createChooser(view, "খুলুন")) }
                                    }
                                })
                            }
                            DropdownMenuItem(text = { Text("Google Drive-এ পাঠান") }, onClick = { menu = false; sendToDrive(d.name) })
                            DropdownMenuItem(text = { Text("ভল্টে রাখুন") }, onClick = { menu = false; vm.moveDocumentToVault(d.name) })
                            DropdownMenuItem(text = { Text("মুছুন") }, onClick = { menu = false; vm.deleteDocument(d.name) })
                        }
                    }
                }
            }
        }
    }
}


@Composable
private fun MsgAction(label: String, onClick: () -> Unit) {
    TextButton(onClick = onClick, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) { Text(label, style = MaterialTheme.typography.labelSmall) }
}
