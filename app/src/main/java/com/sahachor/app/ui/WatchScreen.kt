package com.sahachor.app.ui

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.app.NotificationManagerCompat
import com.sahachor.app.watch.LinkRules
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private fun whenText(ms: Long?) = if (ms == null) "এখনো হয়নি" else SimpleDateFormat("d MMM, HH:mm", Locale.getDefault()).format(Date(ms))

private fun everyText(min: Int) = when {
    min >= 1440 -> "প্রতি ${min / 1440} দিনে"
    min >= 60 -> "প্রতি ${min / 60} ঘণ্টায়"
    else -> "প্রতি $min মিনিটে"
}

/** The Home tab: what the agent found for you, your tasks, and the watched sites. */
@Composable
fun HomeHub(vm: MainViewModel, section: Int, onSection: (Int) -> Unit) {
    val unseen by vm.unseenWatchItems.collectAsState()
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = section == 0, onClick = { onSection(0) }, label = { Text("🏠 আপডেট" + if (unseen.isNotEmpty()) " (${unseen.size})" else "") })
            FilterChip(selected = section == 1, onClick = { onSection(1) }, label = { Text("✅ কাজ") })
            FilterChip(selected = section == 2, onClick = { onSection(2) }, label = { Text("👁 সাইট") })
            FilterChip(selected = section == 3, onClick = { onSection(3) }, label = { Text("💰 হিসাব") })
        }
        Box(Modifier.weight(1f)) {
            when (section) {
                0 -> UpdatesFeed(vm) { onSection(2) }
                1 -> TasksScreen(vm)
                2 -> WatchScreen(vm)
                else -> FinanceScreen(vm)
            }
        }
    }
}

/** Everything the watcher found, newest first. Items newer than the last visit carry a NEW badge. */
@Composable
fun UpdatesFeed(vm: MainViewModel, openSites: () -> Unit) {
    val ctx = LocalContext.current
    val items by vm.watchItems.collectAsState()
    val sites by vm.watchSites.collectAsState()
    val seenAtOpen = remember { vm.settings.watchSeenAt.value }
    LaunchedEffect(items.size) { vm.markWatchSeen() }
    val names = remember(sites) { sites.associate { it.id to it.name } }
    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (items.isEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("এখনো কোনো আপডেট নেই", style = MaterialTheme.typography.titleSmall)
                        Text(if (sites.isEmpty()) "কোনো সাইট দিন, এজেন্ট সেখান থেকে আপনার খোঁজা জিনিস (নতুন ডকুমেন্ট বা খবরের শিরোনাম) এনে এখানে দেখাবে।" else "সাইট দেখা হচ্ছে। কিছু পেলেই এখানে আসবে। সাইটের কার্ডে \"ডায়াগনস্টিক\" চাপলে দেখতে পাবেন সে এখন কী দেখছে।", style = MaterialTheme.typography.bodyMedium)
                        Button(onClick = openSites) { Text(if (sites.isEmpty()) "＋ সাইট যোগ করুন" else "সাইটগুলো দেখুন") }
                    }
                }
            }
        }
        items(items, key = { it.id }) { it2 ->
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text((if (it2.discoveredAt > seenAtOpen) "🆕 " else "") + (it2.subject ?: it2.title), style = MaterialTheme.typography.titleSmall)
                    Text((names[it2.siteId] ?: "") + " · " + whenText(it2.discoveredAt) + (it2.itemDate?.let { d -> " · তারিখ: $d" } ?: ""), style = MaterialTheme.typography.bodySmall)
                    it2.summary?.let { s -> Text(s.take(300), style = MaterialTheme.typography.bodyMedium) }
                    TextButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse(it2.url))) } }) { Text("খুলুন") }
                }
            }
        }
    }
}

@Composable
fun WatchScreen(vm: MainViewModel) {
    val ctx = LocalContext.current
    val sites by vm.watchSites.collectAsState()
    val logs by vm.watchLogs.collectAsState()
    val progress by vm.watchProgress.collectAsState()
    val report by vm.watchReport.collectAsState()
    val msg by vm.watchMessage.collectAsState()
    var url by remember { mutableStateOf("") }
    var goal by remember { mutableStateOf("") }
    var keywords by remember { mutableStateOf("") }
    var interval by remember { mutableStateOf(180) }
    var mode by remember { mutableStateOf("auto") }
    val notifPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    var showForm by remember { mutableStateOf(false) }
    val batteryOk = remember { (ctx.getSystemService(Context.POWER_SERVICE) as? PowerManager)?.isIgnoringBatteryOptimizations(ctx.packageName) ?: true }

    LazyColumn(Modifier.fillMaxSize().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        item {
            Text("সাইটের ঠিকানা আর কী খুঁজবে দিন। এজেন্ট ব্যাকগ্রাউন্ডে নিজে দেখবে, নতুন ডকুমেন্ট এলে পড়ে সারাংশসহ জানাবে। প্রতিটা চেকের আসল ফল (কয়টা পেজ পড়ল, কয়টা লিংক পেল, কী ত্রুটি হলো) নিচে লেখা থাকে; নিজে যাচাই করতে \"ডায়াগনস্টিক\" ও \"পরীক্ষা\" বোতাম আছে।", style = MaterialTheme.typography.bodySmall)
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = { showForm = !showForm }) { Text(if (showForm) "বন্ধ করুন" else "＋ সাইট যোগ করুন") }
                if (sites.isNotEmpty()) OutlinedButton(onClick = { vm.checkWatchNow() }) { Text("সবগুলো এখনই চেক") }
            }
        }
        if (!batteryOk && sites.isNotEmpty()) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Text("⚠ ফোনের ব্যাটারি-সেভার ব্যাকগ্রাউন্ড চেক আটকে দিতে পারে। নিজে নিজে চেক ঠিকমতো চালাতে এই অ্যাপের জন্য ব্যাটারি অপ্টিমাইজেশন বন্ধ করুন।", style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { runCatching { ctx.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)) } }) { Text("ব্যাটারি সেটিংস খুলুন") }
                    }
                }
            }
        }
        msg?.let { m ->
            item {
                Text(m, style = MaterialTheme.typography.bodyMedium)
                LaunchedEffect(m) { kotlinx.coroutines.delay(9000); vm.clearWatchMessage() }
            }
        }
        if (showForm) {
            item {
                GlassCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = url, onValueChange = { url = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("সাইটের ঠিকানা (https://…)") })
                        OutlinedTextField(value = goal, onValueChange = { goal = it }, modifier = Modifier.fillMaxWidth(), label = { Text("কী খুঁজবে? যেমন: নতুন অফিস আদেশ") })
                        OutlinedTextField(value = keywords, onValueChange = { keywords = it }, modifier = Modifier.fillMaxWidth(), singleLine = true, label = { Text("শব্দ (ঐচ্ছিক, কমা দিয়ে)") })
                        Text("কী ধরনের জিনিস?", style = MaterialTheme.typography.bodySmall)
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf("auto" to "অটো", "documents" to "ডকুমেন্ট/ফাইল", "headlines" to "খবর/শিরোনাম").forEach { (v, label) ->
                                FilterChip(selected = mode == v, onClick = { mode = v }, label = { Text(label) })
                            }
                        }
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            listOf(30 to "৩০ মিনিট", 60 to "১ ঘণ্টা", 180 to "৩ ঘণ্টা", 360 to "৬ ঘণ্টা", 1440 to "১ দিন").forEach { (v, label) ->
                                FilterChip(selected = interval == v, onClick = { interval = v }, label = { Text(label) })
                            }
                        }
                        Button(onClick = {
                            if (Build.VERSION.SDK_INT >= 33 && !NotificationManagerCompat.from(ctx).areNotificationsEnabled()) notifPerm.launch(Manifest.permission.POST_NOTIFICATIONS)
                            vm.addWatch(url, goal, keywords, interval, mode)
                            if (url.isNotBlank() && goal.isNotBlank()) { url = ""; goal = ""; keywords = ""; mode = "auto"; showForm = false }
                        }) { Text("যোগ করুন") }
                        Text("ফোন ব্যাকগ্রাউন্ডে সর্বনিম্ন ১৫ মিনিট পরপর চেক চালাতে পারে; সময় একটু এদিক-ওদিক হতে পারে। শুধু https সাইট চলে।", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (sites.isNotEmpty()) item { Text("নজরে থাকা সাইট", style = MaterialTheme.typography.titleMedium) }
        items(sites, key = { it.id }) { s ->
            val myLogs = remember(logs, s.id) { logs.filter { it.siteId == s.id } }
            val busy = progress[s.id]
            var showLog by remember(s.id) { mutableStateOf(false) }
            GlassCard(Modifier.fillMaxWidth()) {
                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(s.name, style = MaterialTheme.typography.titleSmall)
                    Text(s.url, style = MaterialTheme.typography.bodySmall)
                    Text("লক্ষ্য: ${s.goal} · ধরন: " + (if (LinkRules.resolveMode(s.mode, s.goal, s.keywords) == "headlines") "খবর/শিরোনাম" else "ডকুমেন্ট/ফাইল"), style = MaterialTheme.typography.bodySmall)
                    Text("${everyText(s.intervalMin)} · শেষ চেক: ${whenText(s.lastChecked)}" + if (s.baselined) "" else " · প্রথম স্ক্যান বাকি", style = MaterialTheme.typography.bodySmall)
                    Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                        Switch(checked = s.notify, onCheckedChange = { vm.setWatchNotify(s.id, it) })
                        Spacer(Modifier.width(8.dp))
                        Text("🔔 নতুন কিছু পেলে নোটিফিকেশন", style = MaterialTheme.typography.bodySmall)
                    }
                    if (busy != null) {
                        Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                            CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text(busy, style = MaterialTheme.typography.bodySmall)
                        }
                    } else {
                        Text(myLogs.firstOrNull()?.message ?: "এখনো কোনো চেক হয়নি। \"এখনই চেক\" চাপুন।", style = MaterialTheme.typography.bodySmall)
                    }
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(enabled = busy == null, onClick = { vm.runWatch(s.id, "check") }) { Text("এখনই চেক") }
                        OutlinedButton(enabled = busy == null, onClick = { vm.runWatch(s.id, "diagnose") }) { Text("ডায়াগনস্টিক") }
                        OutlinedButton(enabled = busy == null, onClick = { vm.runWatch(s.id, "test") }) { Text("পরীক্ষা") }
                        TextButton(onClick = { showLog = !showLog }) { Text(if (showLog) "লগ বন্ধ" else "লগ (${myLogs.size})") }
                        TextButton(onClick = { vm.removeWatch(s.id) }) { Text("মুছুন") }
                    }
                    if (showLog) {
                        myLogs.take(10).forEach { l -> Text("${whenText(l.ts)}: ${l.message}", style = MaterialTheme.typography.bodySmall) }
                        if (myLogs.isEmpty()) Text("লগ খালি।", style = MaterialTheme.typography.bodySmall)
                    }
                    report?.takeIf { it.first == s.id }?.let { r ->
                        GlassCard(Modifier.fillMaxWidth()) {
                            Column(Modifier.padding(10.dp)) {
                                SelectionContainer { Text(r.second, style = MaterialTheme.typography.bodySmall) }
                                TextButton(onClick = { vm.clearWatchReport() }) { Text("বন্ধ করুন") }
                            }
                        }
                    }
                }
            }
        }
        if (sites.isEmpty() && !showForm) item { Text("এখনো কোনো সাইট নেই। ওপরের বোতামে যোগ করুন।", style = MaterialTheme.typography.bodyMedium) }
    }
}
