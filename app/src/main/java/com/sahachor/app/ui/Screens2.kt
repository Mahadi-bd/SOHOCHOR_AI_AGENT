package com.sahachor.app.ui

import android.Manifest
import androidx.activity.result.PickVisualMediaRequest
import com.sahachor.app.hero.CharacterStore
import com.sahachor.app.agent.Persona
import com.sahachor.app.i18n.Languages
import com.sahachor.app.i18n.Translator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import android.content.Intent
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import com.sahachor.app.R
import com.sahachor.app.core.BioStatus
import com.sahachor.app.core.Biometrics
import com.sahachor.app.llm.maskKey
import com.sahachor.app.docs.Entitlements
import com.sahachor.app.docs.Palette
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun dateText(ms: Long) = SimpleDateFormat("d MMM yyyy, HH:mm", Locale.getDefault()).format(Date(ms))
private fun sizeText(bytes: Long) = if (bytes >= 1024 * 1024) "${bytes / (1024 * 1024)} MB" else "${bytes / 1024 + 1} KB"

private val paletteLabels = mapOf("blue" to "নীল", "green" to "সবুজ", "purple" to "বেগুনি", "orange" to "কমলা", "teal" to "টিল", "red" to "লাল")

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)

@Composable
private fun SwitchRow(title: String, desc: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Text(title); Text(desc, style = MaterialTheme.typography.bodySmall) }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

/** Shown when "অ্যাপ লক" is on and the app was left for a while. */
@Composable
fun LockScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val status = remember { Biometrics.status(ctx) }
    fun unlock() {
        activity?.let { a -> Biometrics.prompt(a, "সহচর আনলক করুন", "আঙুলের ছাপ বা স্ক্রিন লক দিয়ে নিশ্চিত করুন") { ok -> if (ok) vm.session.appLocked.value = false } }
    }
    LaunchedEffect(Unit) {
        if (status == BioStatus.OK) unlock() else vm.session.appLocked.value = false // no lock method left on the phone: do not trap the user
    }
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.life_easy_logo), contentDescription = null, modifier = Modifier.size(96.dp))
        Spacer(Modifier.height(12.dp))
        Text("সহচর · LIFE EASY", style = MaterialTheme.typography.titleLarge)
        Text("অ্যাপ লক করা আছে", style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.height(20.dp))
        Button(onClick = { unlock() }) { Text("আনলক করুন") }
    }
}

@Composable
fun VaultScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val unlocked by vm.session.vaultUnlocked.collectAsState()
    val items by vm.vaultItems.collectAsState()
    val message by vm.vaultMessage.collectAsState()
    val status = remember { Biometrics.status(ctx) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) vm.importToVault(uri) }

    fun unlock() {
        activity?.let { a ->
            Biometrics.prompt(a, "ভল্ট খুলুন", "আঙুলের ছাপ বা স্ক্রিন লক দিয়ে নিশ্চিত করুন") { ok ->
                if (ok) { vm.session.vaultUnlocked.value = true; vm.refreshVault() }
            }
        }
    }
    LaunchedEffect(Unit) { if (!vm.session.vaultUnlocked.value && status == BioStatus.OK && vm.vaultReady()) unlock() else vm.refreshVault() }

    if (!vm.vaultReady()) {
        Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) { Text("এই ফোনে ভল্টের এনক্রিপশন চালু করা যায়নি।", textAlign = TextAlign.Center) }
        return
    }
    if (!unlocked) {
        Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
            Text("🔒", style = MaterialTheme.typography.displayMedium)
            Text("ভল্ট লক করা আছে", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(8.dp))
            Text("এখানকার গোপন ফাইল এনক্রিপ্ট হয়ে থাকে এবং কখনো AI বা ইন্টারনেটে পাঠানো হয় না।", textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(16.dp))
            if (status == BioStatus.OK) Button(onClick = { unlock() }) { Text("আঙুলের ছাপ / স্ক্রিন লক দিয়ে খুলুন") }
            else Text(Biometrics.message(status), color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
        }
        return
    }
    var newNote by remember { mutableStateOf(false) }
    var viewNote by remember { mutableStateOf<Pair<String, String>?>(null) }
    val clipboard = LocalClipboardManager.current
    if (newNote) {
        var title by remember { mutableStateOf("") }
        var body by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { newNote = false },
            title = { Text("নতুন সিকিউর নোট") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = title, onValueChange = { title = it }, singleLine = true, label = { Text("নাম (যেমন: টিন পাসওয়ার্ড)") })
                    OutlinedTextField(value = body, onValueChange = { body = it }, label = { Text("লেখা বা পাসওয়ার্ড") }, minLines = 3)
                    Text("এটা এনক্রিপ্ট হয়ে শুধু এই ফোনে থাকে; AI বা ইন্টারনেটে যায় না।", style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(enabled = body.isNotBlank(), onClick = { vm.addVaultNote(title, body); newNote = false }) { Text("সংরক্ষণ") } },
            dismissButton = { TextButton(onClick = { newNote = false }) { Text("বাতিল") } },
        )
    }
    viewNote?.let { (name, text) ->
        AlertDialog(
            onDismissRequest = { viewNote = null },
            title = { Text("📝 $name") },
            text = { SelectionContainer { Text(text) } },
            confirmButton = { TextButton(onClick = { clipboard.setText(AnnotatedString(text)) }) { Text("কপি") } },
            dismissButton = { TextButton(onClick = { viewNote = null }) { Text("বন্ধ") } },
        )
    }
    Column(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("🔓 ভল্ট খোলা", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { vm.lockVault() }) { Text("লক করুন") }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = { vm.session.holdLock(); picker.launch(arrayOf("*/*")) }) { Text("ফাইল যোগ") }
            OutlinedButton(onClick = { newNote = true }) { Text("📝 নোট / পাসওয়ার্ড") }
        }
        message?.let { m -> Text(m, style = MaterialTheme.typography.bodySmall); LaunchedEffect(m) { kotlinx.coroutines.delay(6000); vm.clearVaultMessage() } }
        if (items.isEmpty()) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { Text("ভল্টে কোনো ফাইল নেই। ডকুমেন্ট ট্যাব থেকে \"ভল্টে রাখুন\" চাপুন, বা ওপরের বোতামে ফাইল যোগ করুন।", textAlign = TextAlign.Center) }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(items, key = { it.id }) { item ->
                    GlassCard(Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            val isNote = item.name.endsWith(".note.txt")
                            Text((if (isNote) "📝 " else "🔒 ") + item.name.removeSuffix(".note.txt"), style = MaterialTheme.typography.titleSmall)
                            Text("${sizeText(item.size)} · ${dateText(item.addedAt)}", style = MaterialTheme.typography.bodySmall)
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (isNote) TextButton(onClick = {
                                    vm.session.holdLock(60_000)
                                    vm.readVaultNote(item.id) { t -> viewNote = Pair(item.name.removeSuffix(".note.txt"), t ?: "পড়া যায়নি।") }
                                }) { Text("দেখুন") } else TextButton(onClick = {
                                    vm.session.holdLock(15_000)
                                    vm.prepareVaultOpen(item) { uri ->
                                        if (uri != null) runCatching {
                                            ctx.startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(uri, item.mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
                                        }
                                    }
                                }) { Text("খুলুন") }
                                TextButton(onClick = { vm.deleteFromVault(item.id) }) { Text("মুছুন") }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** One collapsible group of settings: icon, title and a one-line summary while closed. */
@Composable
private fun SettingsGroup(icon: String, title: String, summary: String, open: Boolean, onToggle: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    GlassCard(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().clickable { onToggle() }.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(icon, style = MaterialTheme.typography.headlineSmall)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium)
                if (!open) Text(summary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
            Text(if (open) "▴" else "▾", style = MaterialTheme.typography.titleMedium)
        }
        if (open) Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

/** A label with a drop-down list of choices (value to label pairs). */
@Composable
private fun ChoiceDropdown(label: String, options: List<Pair<String, String>>, selected: String, raw: Boolean = false, onSelect: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Box {
            val shown = (options.firstOrNull { it.first == selected }?.second ?: selected) + "  ▾"
            OutlinedButton(onClick = { open = true }) { if (raw) androidx.compose.material3.Text(shown) else Text(shown) }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                options.forEach { (v, l) -> DropdownMenuItem(text = { if (raw) androidx.compose.material3.Text(l) else Text(l) }, onClick = { open = false; onSelect(v) }) }
            }
        }
    }
}

@Composable
fun SettingsScreen(vm: MainViewModel, onAddKey: () -> Unit, onOpenMemory: () -> Unit) {
    val ctx = LocalContext.current
    val activity = ctx as? FragmentActivity
    val s = vm.settings
    val themeMode by s.themeMode.collectAsState()
    val docTheme by s.docTheme.collectAsState()
    val appLock by s.appLock.collectAsState()
    val secure by s.secureScreen.collectAsState()
    val keys by vm.keyList.collectAsState()
    val pro by Entitlements.proState.collectAsState()
    val bill by vm.billing.state.collectAsState()
    val voiceAuto by s.voiceAutoSend.collectAsState()
    val speak by s.speakReplies.collectAsState()
    val voiceLang by s.voiceLang.collectAsState()
    val role by s.agentRole.collectAsState()
    val tone by s.agentTone.collectAsState()
    val length by s.agentLength.collectAsState()
    val custom by s.customInstructions.collectAsState()
    val lang by s.language.collectAsState()
    val heroMode by s.heroMode.collectAsState()
    val heroAuto by s.heroAutoRotate.collectAsState()
    val faceV by s.faceVersion.collectAsState()
    val charMsg by vm.characterMessage.collectAsState()
    val hasPhoto = remember(faceV) { CharacterStore.has(ctx) }
    val facePicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) vm.setCharacterPhoto(uri) }
    val ticker by s.tickerEnabled.collectAsState()
    val popup by s.popupEnabled.collectAsState()
    var confirmClear by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf<String?>(null) }
    var openGroup by rememberSaveable { mutableStateOf("") }
    var notifRefresh by remember { mutableStateOf(0) }
    val notifOn = remember(notifRefresh) { NotificationManagerCompat.from(ctx).areNotificationsEnabled() }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { notifRefresh++ }
    val version = remember { runCatching { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName }.getOrNull().orEmpty() }
    LaunchedEffect(Unit) { vm.refreshKeys() }
    fun toggle(key: String) { openGroup = if (openGroup == key) "" else key }
    val themeLabel = mapOf("neon" to "নিওন", "grove" to "গ্রিন-অরেঞ্জ", "dark" to "নিওন", "light" to "হালকা", "system" to "সিস্টেম")[themeMode] ?: "নিওন"

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("⚙ সেটিংস", style = MaterialTheme.typography.headlineSmall)

        SettingsGroup("🌐", "Language", "Now: " + Languages.byCode(lang).native, openGroup == "lang", { toggle("lang") }) {
            ChoiceDropdown("Language", Languages.all.map { it.code to it.native }, lang, raw = true) { s.setLanguage(it); Translator.setLanguage(it) }
            val prog = Translator.progress.value
            if (prog != null) {
                LinearProgressIndicator(progress = { prog.first.toFloat() / prog.second.coerceAtLeast(1) }, modifier = Modifier.fillMaxWidth())
                Text("Translating the app… ${prog.first}/${prog.second}", style = MaterialTheme.typography.bodySmall)
            }
            Translator.status.value?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
            if (lang != "bn" && lang != "en") OutlinedButton(onClick = { Translator.retry() }) { Text("Translate again") }
            Text("Bengali and English are built in. Other languages are translated once with your AI key and saved on this phone. Chose the wrong language by mistake? Open Settings → Language and pick English.", style = MaterialTheme.typography.bodySmall)
        }

        SettingsGroup("🎭", "হোম ক্যারেক্টার", "মোড: ${when (heroMode) { "off" -> "বন্ধ"; "light" -> "হালকা হলোগ্রাম"; else -> "লাইভ 3D হলোগ্রাম" }} · ছবি: ${if (hasPhoto) "আপনার" else "মূল"}", openGroup == "hero", { toggle("hero") }) {
            ChoiceDropdown("হোমের উপরের অংশ", listOf("3d" to "লাইভ 3D হলোগ্রাম", "light" to "হালকা হলোগ্রাম", "off" to "বন্ধ"), heroMode) { s.setHeroMode(it) }
            SwitchRow("নিজে নিজে ঘুরবে", "ছোঁয়া না দিলে ক্যারেক্টার ধীরে ঘুরবে। আঙুলে ঘুরিয়ে আর দুই আঙুলে জুম করা যায়।", heroAuto) { s.setHeroAutoRotate(it) }
            OutlinedButton(onClick = { facePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) { Text("📷 আমার ছবি বাছুন") }
            if (hasPhoto) OutlinedButton(onClick = { vm.resetCharacter() }) { Text("মূল চেহারা ফিরিয়ে আনুন") }
            charMsg?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            Text("ছবি শুধু এই ফোনে থাকে, কোথাও যায় না। মুখ সোজা সামনে থাকা ভালো আলোর সেলফি দিলে সবচেয়ে ভালো দেখায়। কম র‍্যামের ফোনে নিজে থেকেই হালকা হলোগ্রাম চলে।", style = MaterialTheme.typography.bodySmall)
        }

        SettingsGroup("💼", "ভূমিকা ও ভাষাভঙ্গি", (Persona.roles.firstOrNull { it.id == role }?.label ?: "") + " · " + (Persona.tones.firstOrNull { it.id == tone }?.label ?: ""), openGroup == "persona", { toggle("persona") }) {
            ChoiceDropdown("এজেন্ট কোন ভূমিকায় কাজ করবে", Persona.roles.map { it.id to it.label }, role) { s.setAgentRole(it) }
            ChoiceDropdown("কথার ধরন (Tone of voice)", Persona.tones.map { it.id to it.label }, tone) { s.setAgentTone(it) }
            ChoiceDropdown("উত্তরের দৈর্ঘ্য", Persona.lengths.map { it.id to it.label }, length) { s.setAgentLength(it) }
            OutlinedTextField(value = custom, onValueChange = { s.setCustomInstructions(it) }, modifier = Modifier.fillMaxWidth(), minLines = 3, label = { Text("আপনার নিজের নির্দেশনা (ঐচ্ছিক)") })
            Text("যেমন: \"সবসময় সংক্ষেপে বুলেট পয়েন্টে লিখবে\"। এজেন্ট সব চ্যাটে এটা মেনে চলবে।", style = MaterialTheme.typography.bodySmall)
        }

        SettingsGroup("🤖", "AI ও কী", if (keys.isEmpty()) "কোনো কী নেই" else "${keys.size}টি কী · ${keys.first().type.label}", openGroup == "ai", { toggle("ai") }) {
            if (keys.isEmpty()) Text("কোনো কী যোগ করা নেই।", style = MaterialTheme.typography.bodySmall)
            keys.forEach { cfg ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("${cfg.type.label} · ${maskKey(cfg.apiKey)}", style = MaterialTheme.typography.titleSmall)
                        Text("মডেল: ${cfg.model}" + if (cfg.valid) "" else " · কী কাজ করছে না", style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { vm.removeKey(cfg) }) { Text("মুছুন") }
                }
            }
            OutlinedButton(onClick = onAddKey) { Text("＋ কী যোগ করুন") }
        }

        SettingsGroup("🎨", "চেহারা ও ডকুমেন্ট", "থিম: $themeLabel · ডকুমেন্ট রং: ${if (docTheme == "auto") "অটো" else (paletteLabels[docTheme] ?: docTheme)}", openGroup == "look", { toggle("look") }) {
            ChoiceDropdown("অ্যাপের থিম", listOf("neon" to "নিওন", "grove" to "গ্রিন-অরেঞ্জ", "light" to "হালকা", "system" to "সিস্টেম"), if (themeMode == "dark") "neon" else themeMode) { s.setThemeMode(it) }
            ChoiceDropdown("ডকুমেন্টের রং (PDF, Word, স্লাইড)", listOf("auto" to "অটো") + Palette.names.map { it to (paletteLabels[it] ?: it) }, docTheme) { s.setDocTheme(it) }
        }

        SettingsGroup("🎙", "ভয়েস", "ভাষা: ${if (voiceLang == "auto") Languages.byCode(lang).native else Languages.nativeOfTag(voiceLang)} · উত্তর পড়া ${if (speak) "চালু" else "বন্ধ"}", openGroup == "voice", { toggle("voice") }) {
            ChoiceDropdown("কথা বলার ভাষা", listOf("auto" to Translator.tr("অটো (অ্যাপের ভাষা অনুযায়ী)")) + Languages.all.map { it.speech to it.native }, voiceLang, raw = true) { s.setVoiceLang(it) }
            SwitchRow("কথা শেষ হলেই পাঠান", "মাইকে বলা শেষ হলে নিজে থেকে এজেন্টকে পাঠাবে", voiceAuto) { s.setVoiceAutoSend(it) }
            SwitchRow("উত্তর পড়ে শোনান", "এজেন্টের উত্তর ফোনের ভয়েসে পড়বে (বাংলা ভয়েস ইনস্টল থাকলে বাংলায়)", speak) { s.setSpeakReplies(it) }
        }

        SettingsGroup("🔔", "নোটিফিকেশন ও আপডেট", (if (notifOn) "নোটিফিকেশন চালু" else "নোটিফিকেশন বন্ধ") + " · " + "টিকার ${if (ticker) "চালু" else "বন্ধ"}", openGroup == "notif", { toggle("notif") }) {
            Text(if (notifOn) "✅ ফোনের নোটিফিকেশন চালু আছে।" else "⚠ ফোনের নোটিফিকেশন বন্ধ: নতুন আপডেট ও রিমাইন্ডার ফোনে দেখানো যাবে না।", style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (!notifOn) Button(onClick = { if (Build.VERSION.SDK_INT >= 33) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS) else runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) } }) { Text("অনুমতি দিন") }
                OutlinedButton(onClick = { vm.testNotification(); notifRefresh++ }) { Text("🔔 পরীক্ষা পাঠান") }
                OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)) } }) { Text("শব্দ ও ধরন") }
            }
            SwitchRow("নিউজ টিকার", "নতুন আপডেট অ্যাপের ওপরে ডান থেকে বামে চলমান লেখা হিসেবে দেখাবে (অন্য কিছুর ওপর চাপবে না)। অ্যাপ খোলা থাকলে এর বদলে আলাদা নোটিফিকেশন আসে না।", ticker) { s.setTickerEnabled(it) }
            SwitchRow("পপআপ জানালা", "নতুন আপডেট এলে একটা পপআপ দেখাবে", popup) { s.setPopupEnabled(it) }
        }

        SettingsGroup("🔒", "নিরাপত্তা", "অ্যাপ লক ${if (appLock) "চালু" else "বন্ধ"} · স্ক্রিনশট ${if (secure) "বন্ধ" else "চালু"}", openGroup == "security", { toggle("security") }) {
            SwitchRow("অ্যাপ লক", "অ্যাপে ফিরলে আঙুলের ছাপ বা স্ক্রিন লক চাইবে", appLock) { want ->
                val st = Biometrics.status(ctx)
                if (st != BioStatus.OK) note = Biometrics.message(st)
                else activity?.let { a ->
                    Biometrics.prompt(a, if (want) "অ্যাপ লক চালু করুন" else "অ্যাপ লক বন্ধ করুন", "আপনিই কি না নিশ্চিত করুন") { ok -> if (ok) s.setAppLock(want) }
                }
            }
            SwitchRow("স্ক্রিনশট ও স্ক্রিন রেকর্ড বন্ধ", "অ্যাপের স্ক্রিন ছবি তোলা বা রেকর্ড করা যাবে না", secure) { v ->
                s.setSecureScreen(v); (activity as? MainActivity)?.applySecure(v)
            }
            note?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }

        SettingsGroup("🧠", "মেমোরি ও ডেটা", "AI যা মনে রেখেছে · চ্যাট মোছা", openGroup == "data", { toggle("data") }) {
            Text("এজেন্ট আপনার স্থায়ী তথ্য ও পছন্দ (যেমন নাম, ভাষার ধরন) মনে রাখে। পাসওয়ার্ড বা গোপন তথ্য রাখে না।", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onOpenMemory) { Text("AI যা মনে রেখেছে দেখুন") }
            OutlinedButton(onClick = { confirmClear = true }) { Text("সব চ্যাটের ইতিহাস মুছুন") }
        }

        SettingsGroup("⭐", "LIFE EASY Pro", if (pro) "চালু · লোগো ছাড়া ডকুমেন্ট" else "ডকুমেন্ট থেকে লোগো সরান", openGroup == "pro", { toggle("pro") }) {
            if (pro) {
                Text("✅ চালু আছে: ডকুমেন্টে LIFE EASY লোগো ও নাম থাকে না।")
            } else {
                Text("ডকুমেন্ট (PDF, Word, স্লাইড…) থেকে LIFE EASY লোগো ও নাম সরান।")
                if (bill.loading) Text("লোড হচ্ছে…", style = MaterialTheme.typography.bodySmall)
                else if (!bill.available) Text("Google Play সংযোগ পাওয়া যাচ্ছে না। Play Store থেকে ইনস্টল করা অ্যাপে এটা চালু হবে।", style = MaterialTheme.typography.bodySmall)
                else if (!bill.productFound) Text("সাবস্ক্রিপশন প্ল্যান এখনো Play Console-এ তৈরি হয়নি।", style = MaterialTheme.typography.bodySmall)
                else Button(onClick = { activity?.let { vm.billing.buy(it) } }) { Text("সাবস্ক্রাইব করুন" + (bill.price?.let { " · $it" } ?: "")) }
            }
            bill.message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
            OutlinedButton(onClick = { vm.billing.refresh() }) { Text("কেনা পুনরুদ্ধার / আবার দেখুন") }
        }

        SettingsGroup("☁", "Google", "Drive-এ ডকুমেন্ট পাঠানো", openGroup == "google", { toggle("google") }) {
            Text("ডকুমেন্ট ট্যাবে প্রতিটা ফাইলের ⋮ মেনুতে \"Google Drive-এ পাঠান\" চাপলে আপনার Drive-এ আসল Google Docs/Sheets/Slides ফাইল তৈরি হয়। অ্যাপ শুধু নিজের তৈরি ফাইলই দেখতে পারে।", style = MaterialTheme.typography.bodySmall)
        }

        SettingsGroup("ℹ", "সম্পর্কে", "সংস্করণ $version", openGroup == "about", { toggle("about") }) {
            Text("সহচর · LIFE EASY\nসংস্করণ $version\nআপনার API কী ও ডেটা শুধু এই ফোনে এনক্রিপ্টেড থাকে।", style = MaterialTheme.typography.bodySmall)
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = { Text("সব চ্যাট মুছবেন?") },
            text = { Text("সব চ্যাট ও বার্তা মুছে যাবে। কাজ, স্মৃতি, ডকুমেন্ট ও ভল্ট থেকে যাবে।") },
            confirmButton = { TextButton(onClick = { vm.clearChat(); confirmClear = false }) { Text("মুছুন") } },
            dismissButton = { TextButton(onClick = { confirmClear = false }) { Text("বাতিল") } },
        )
    }
}
