package com.sahachor.app.ui

import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.sahachor.app.SahachorApp
import com.sahachor.app.agent.*
import com.sahachor.app.core.AppSettings
import com.sahachor.app.core.SessionLock
import com.sahachor.app.data.*
import com.sahachor.app.llm.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.sahachor.app.billing.BillingManager
import com.sahachor.app.hero.CharacterStore
import com.sahachor.app.hero.FaceCrop
import com.sahachor.app.chat.AttachResult
import com.sahachor.app.chat.Attached
import com.sahachor.app.chat.AttachmentFormat
import com.sahachor.app.chat.AttachmentReader
import com.sahachor.app.core.SecretGuard
import com.sahachor.app.finance.Finance
import com.sahachor.app.finance.Statement
import com.sahachor.app.finance.Ledger
import com.sahachor.app.finance.Kinds
import com.sahachor.app.finance.FinanceReports
import com.sahachor.app.agent.FinanceCtx
import com.sahachor.app.finance.Money
import com.sahachor.app.google.DriveExporter
import com.sahachor.app.reminders.Notifier
import com.sahachor.app.vault.VaultItem
import com.sahachor.app.vault.VaultNames
import com.sahachor.app.vault.VaultStore
import com.sahachor.app.vault.readLimited
import com.sahachor.app.voice.SpeechText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.sahachor.app.watch.WatchEngine
import com.sahachor.app.watch.CheckSummary
import com.sahachor.app.watch.WatchScheduler

data class SetupUi(val busy: Boolean = false, val connected: Boolean = false, val errorMessage: String? = null, val errorFix: String? = null)
data class ChatUi(
    val messages: List<Message> = emptyList(), val sending: Boolean = false, val error: LlmError? = null,
    val hasProvider: Boolean = false, val keys: Int = 0, val dbReady: Boolean = true, val pending: PendingAction? = null, val notice: String? = null,
    val status: String? = null, val elapsedSec: Int = 0,
    /** Names of files attached to the message being written. */
    val attachments: List<String> = emptyList(),
    /** A message that looks like a password or secret, held back until the user decides. */
    val secretText: String? = null,
)
data class SearchHit(val conversationId: Long, val title: String, val snippet: String)
data class DocItem(val name: String, val sizeKb: Long, val modified: Long)
data class DriveMsg(val text: String, val link: String? = null)

class MainViewModel(private val app: SahachorApp) : ViewModel() {
    val settings: AppSettings get() = app.settings
    val session: SessionLock get() = app.session
    val billing: BillingManager get() = app.billing
    val speaking: StateFlow<Boolean> get() = app.speaker.speaking

    private val _driveMessage = MutableStateFlow<DriveMsg?>(null)
    val driveMessage: StateFlow<DriveMsg?> = _driveMessage
    fun setDriveMessage(text: String?) { _driveMessage.value = text?.let { DriveMsg(it) } }

    /** Creates a native Google Doc, Sheet or Slides file in the user's Drive from a document. The token is used once and discarded. */
    fun uploadToDrive(name: String, token: String) {
        viewModelScope.launch {
            _driveMessage.value = DriveMsg("Google Drive-এ পাঠানো হচ্ছে…")
            val f = withContext(Dispatchers.IO) { app.documents.fileOf(name) }
            if (f == null) { _driveMessage.value = DriveMsg("ফাইল পাওয়া যায়নি।"); return@launch }
            val r = DriveExporter.upload(token, f)
            _driveMessage.value = DriveMsg(r.message, r.link)
        }
    }

    private val _setup = MutableStateFlow(SetupUi())
    val setup: StateFlow<SetupUi> = _setup
    private val _chat = MutableStateFlow(ChatUi(hasProvider = app.router.hasProvider(), keys = keyCount()))
    val chat: StateFlow<ChatUi> = _chat
    private val _tasks = MutableStateFlow<List<TaskItem>>(emptyList())
    val tasks: StateFlow<List<TaskItem>> = _tasks
    private val _memories = MutableStateFlow<List<Memory>>(emptyList())
    val memories: StateFlow<List<Memory>> = _memories
    private val _documents = MutableStateFlow<List<DocItem>>(emptyList())
    val documents: StateFlow<List<DocItem>> = _documents
    private val _keyList = MutableStateFlow(app.router.providers())
    val keyList: StateFlow<List<ProviderConfig>> = _keyList
    private val _watchSites = MutableStateFlow<List<WatchSite>>(emptyList())
    val watchSites: StateFlow<List<WatchSite>> = _watchSites
    private val _watchItems = MutableStateFlow<List<WatchItem>>(emptyList())
    val watchItems: StateFlow<List<WatchItem>> = _watchItems
    /** Finds the user has not looked at yet (newer than the moment the Home feed was last opened). */
    val unseenWatchItems: StateFlow<List<WatchItem>> = combine(_watchItems, app.settings.watchSeenAt) { items, seen -> items.filter { it.discoveredAt > seen } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    private val _books = MutableStateFlow<List<Book>>(emptyList())
    val books: StateFlow<List<Book>> = _books
    private val _activeBook = MutableStateFlow(app.settings.financeBook.value)
    val activeBook: StateFlow<Long> = _activeBook
    private val _statement = MutableStateFlow<Statement?>(null)
    val statement: StateFlow<Statement?> = _statement
    private val _cashNow = MutableStateFlow<Long?>(null)
    val cashNow: StateFlow<Long?> = _cashNow
    private val _characterMessage = MutableStateFlow<String?>(null)
    val characterMessage: StateFlow<String?> = _characterMessage
    private val _reportMessage = MutableStateFlow<String?>(null)
    val reportMessage: StateFlow<String?> = _reportMessage
    private val _financeOffset = MutableStateFlow(0)
    val financeOffset: StateFlow<Int> = _financeOffset
    private var txnJob: kotlinx.coroutines.Job? = null
    private val _conversations = MutableStateFlow<List<Conversation>>(emptyList())
    val conversations: StateFlow<List<Conversation>> = _conversations
    private val _projects = MutableStateFlow<List<Project>>(emptyList())
    val projects: StateFlow<List<Project>> = _projects
    private val _activeConv = MutableStateFlow<Conversation?>(null)
    val activeConversation: StateFlow<Conversation?> = _activeConv
    private val _searchHits = MutableStateFlow<List<SearchHit>>(emptyList())
    val searchHits: StateFlow<List<SearchHit>> = _searchHits
    private var msgJob: kotlinx.coroutines.Job? = null
    private val attached = mutableListOf<Attached>()
    private var hadImages = false
    private val _watchLogs = MutableStateFlow<List<WatchLog>>(emptyList())
    val watchLogs: StateFlow<List<WatchLog>> = _watchLogs
    private val _watchProgress = MutableStateFlow<Map<Long, String>>(emptyMap())
    val watchProgress: StateFlow<Map<Long, String>> = _watchProgress
    private val _watchReport = MutableStateFlow<Pair<Long, String>?>(null)
    val watchReport: StateFlow<Pair<Long, String>?> = _watchReport
    private val _watchMessage = MutableStateFlow<String?>(null)
    val watchMessage: StateFlow<String?> = _watchMessage
    private val _vaultItems = MutableStateFlow<List<VaultItem>>(emptyList())
    val vaultItems: StateFlow<List<VaultItem>> = _vaultItems
    private val _vaultMessage = MutableStateFlow<String?>(null)
    val vaultMessage: StateFlow<String?> = _vaultMessage

    private var db: AppDatabase? = null
    private var engine: AgentEngine? = null
    private var cid: Long? = null
    private var sendJob: Job? = null
    private val ready = CompletableDeferred<Unit>() // completes once the DB state and agent are known
    private val localMessages = mutableListOf<Message>() // only used when the DB is unavailable

    init {
        app.router.onRetry = { s -> _chat.update { it.copy(status = s) } }
        viewModelScope.launch { bootstrap() }
        refreshDocuments()
    }

    private fun keyCount() = app.router.providers().count { it.valid }

    private suspend fun bootstrap() {
        val d = app.dbDeferred.await()
        db = d
        engine = buildEngine(d)
        if (d == null) { _chat.update { it.copy(dbReady = false) }; ready.complete(Unit); return }
        val id = try {
            d.chat().latestConversationId() ?: d.chat().insertConversation(Conversation(title = DEFAULT_TITLE, createdAt = System.currentTimeMillis()))
        } catch (e: Exception) { _chat.update { it.copy(dbReady = false) }; db = null; engine = buildEngine(null); ready.complete(Unit); return }
        cid = id
        ready.complete(Unit)
        openConversation(id)
        try {
            if (d.books().count() == 0) d.books().insert(Book(id = 1, name = "ব্যক্তিগত", kind = "personal", openingMinor = 0, createdAt = System.currentTimeMillis()))
        } catch (e: Exception) { /* the screen will show an empty book list */ }
        coroutineScope {
            launch { d.books().all().collect { _books.value = it } }
            selectFinanceMonth(0)
            launch { d.chat().conversations().collect { _conversations.value = it } }
            launch { d.projects().all().collect { _projects.value = it } }
            launch { d.tasks().all().collect { _tasks.value = it } }
            launch { d.memory().all().collect { _memories.value = it } }
            launch { d.watch().sites().collect { _watchSites.value = it } }
            launch { d.watch().recentItems(60).collect { _watchItems.value = it } }
            launch { d.watch().recentLogs(300).collect { _watchLogs.value = it } }
        }
    }

    private fun fin(d: AppDatabase) = FinanceCtx(d.txns(), d.books(), { _activeBook.value }, app, app.documents)

    private fun buildEngine(d: AppDatabase?): AgentEngine {
        val tools: List<Tool> = buildList {
            add(FetchUrlTool())
            add(CreateDocumentTool(app.documents) { app.settings.docTheme.value.takeIf { it != "auto" } })
            add(ZipDocumentsTool(app.documents)); addAll(PhoneTools.all(app))
            if (d != null) addAll(listOf(
                AddTransactionsTool(fin(d)), AddTransactionsTool(fin(d), "add_transaction"), FinanceSummaryTool(fin(d)), ListDuesTool(fin(d)), CreateBookTool(fin(d)),
                SetOpeningBalanceTool(fin(d)), ListBooksTool(fin(d)), FinanceReportTool(fin(d)), DeleteTransactionTool(fin(d)),
                WatchAddTool(d.watch(), app), WatchListTool(d.watch()), WatchRemoveTool(d.watch()), WatchCheckNowTool(app),
                SearchSiteTool(WatchEngine(app, d.watch(), app.router, notify = { t, x, u, i -> Notifier.showWatch(app, i, t, x, u) })),
                CreateReminderTool(d, app.scheduler), ListTasksTool(d), CompleteTaskTool(d, app.scheduler),
                DeleteTaskTool(d, app.scheduler), RememberTool(d), RecallTool(d),
            ))
        }
        return AgentEngine(
            chatter = app.router, tools = tools,
            memoryContext = { d?.memory()?.top(15)?.joinToString("\n") { "- ${it.type}/${it.key}: ${it.value}" }.orEmpty() },
            audit = { action, detail -> d?.audit()?.insert(AuditLog(ts = System.currentTimeMillis(), action = action, detail = detail)) },
            onStatus = { s -> _chat.update { it.copy(status = s) } },
        )
    }

    fun resetSetup() { _setup.value = SetupUi() } // so the add-key screen does not close itself because of an earlier success

    fun connect(raw: String, forced: ProviderType) {
        if (_setup.value.busy) return
        _setup.value = SetupUi(busy = true)
        viewModelScope.launch {
            when (val r = app.keySetup.connect(raw, forced)) {
                is SetupResult.Success -> {
                    app.router.add(r.config)
                    refreshKeys()
                    _chat.update { it.copy(hasProvider = true, keys = keyCount(), notice = r.note) }
                    _setup.value = SetupUi(connected = true)
                }
                is SetupResult.Failure -> _setup.value = SetupUi(errorMessage = r.error.message, errorFix = r.error.fix)
            }
        }
    }

    // ---- Site watching ----
    fun clearWatchMessage() { _watchMessage.value = null }

    fun addWatch(url: String, goal: String, keywords: String, intervalMin: Int, mode: String = "auto") {
        val d = db ?: run { _watchMessage.value = "ডেটাবেস চালু নেই।"; return }
        val u = UrlGuard.parse(url.trim()) ?: run { _watchMessage.value = "শুধু https:// দিয়ে শুরু হওয়া ঠিকানা চলে।"; return }
        if (goal.isBlank()) { _watchMessage.value = "কী খুঁজবে তা লিখুন।"; return }
        viewModelScope.launch {
            if (d.watch().siteByUrl(u.toString()) != null) { _watchMessage.value = "এই সাইট আগেই যোগ করা আছে।"; return@launch }
            d.watch().insertSite(WatchSite(url = u.toString(), name = u.host, goal = goal.trim().take(300), keywords = keywords.trim().take(300), intervalMin = intervalMin, lastChecked = null, active = true, baselined = false, createdAt = System.currentTimeMillis(), notify = true, mode = mode))
            WatchScheduler.runNow(app)
            _watchMessage.value = "যোগ হয়েছে। প্রথম স্ক্যান ব্যাকগ্রাউন্ডে চলছে: এখন যা আছে চুপচাপ মনে রাখবে, নতুন এলে নোটিফিকেশন দেবে।"
        }
    }

    fun removeWatch(id: Long) {
        val d = db ?: return
        viewModelScope.launch { d.watch().deleteItemsOf(id); d.watch().deleteLogsOf(id); d.watch().deleteSite(id) }
    }

    private fun uiWatchEngine(d: AppDatabase) = WatchEngine(app, d.watch(), app.router, notify = { t, x, u, i -> Notifier.showWatch(app, i, t, x, u) }, progress = { id, text ->
        _watchProgress.update { it + (id to text) }
    })

    /** Runs one real check here in the app with live progress. mode: check | diagnose | test. */
    fun runWatch(siteId: Long, mode: String) {
        val d = db ?: return
        if (_watchProgress.value.containsKey(siteId)) return
        _watchProgress.update { it + (siteId to "শুরু হচ্ছে…") }
        viewModelScope.launch {
            try {
                val site = d.watch().siteById(siteId) ?: return@launch
                val engine = uiWatchEngine(d)
                val text = when (mode) {
                    "diagnose" -> engine.diagnose(site)
                    "test" -> engine.testLatest(site)
                    else -> engine.checkSite(site).message
                }
                _watchReport.value = Pair(siteId, text)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                _watchReport.value = Pair(siteId, "❌ ত্রুটি: ${e.javaClass.simpleName}")
            } finally {
                _watchProgress.update { it - siteId }
            }
        }
    }

    fun checkWatchNow() {
        val d = db ?: return
        viewModelScope.launch {
            val sites = d.watch().allSites()
            if (sites.isEmpty()) { _watchMessage.value = "কোনো সাইট নেই।"; return@launch }
            _watchMessage.value = "সব সাইট চেক হচ্ছে… প্রতিটার নিচে ফল দেখাবে।"
            for (s in sites) runWatchAndWait(d, s.id)
            _watchMessage.value = "সব সাইটের চেক শেষ। প্রতিটা সাইটের নিচে ফল দেখুন।"
        }
    }

    private suspend fun runWatchAndWait(d: AppDatabase, id: Long) {
        _watchProgress.update { it + (id to "শুরু হচ্ছে…") }
        try {
            val site = d.watch().siteById(id) ?: return
            uiWatchEngine(d).checkSite(site)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            /* the failure is already visible in the log of that site */
        } finally {
            _watchProgress.update { it - id }
        }
    }

    fun clearWatchReport() { _watchReport.value = null }

    // ---- Ledger ----
    /** Shows the statement of the open book for the month that is `offset` months from now (0 = this month, -1 = last month). */
    fun selectFinanceMonth(offset: Int) {
        val d = db ?: return
        _financeOffset.value = offset
        txnJob?.cancel()
        val (from, to) = Finance.monthRange(offset)
        val bookId = _activeBook.value
        txnJob = viewModelScope.launch {
            combine(d.txns().allFlow(bookId), d.books().all()) { all, books -> Pair(all, books.firstOrNull { it.id == bookId } ?: books.firstOrNull()) }
                .collect { (all, book) ->
                    _statement.value = book?.let { Ledger.statement(it, all, from, to) }
                    _cashNow.value = book?.let { b -> b.openingMinor + all.sumOf { t -> Ledger.cashDelta(t) } }
                }
        }
    }

    fun selectBook(id: Long) {
        _activeBook.value = id
        app.settings.setFinanceBook(id)
        selectFinanceMonth(_financeOffset.value)
    }

    /** Returns an error message for the screen, or null when the book was created (and is now open). */
    suspend fun createBook(name: String, kind: String, openingText: String): String? {
        val d = db ?: return "ডেটাবেস চালু নেই।"
        if (name.isBlank()) return "খাতার একটা নাম দিন।"
        if (_books.value.any { it.name.equals(name.trim(), ignoreCase = true) }) return "এই নামে খাতা আগেই আছে।"
        val opening = if (openingText.isBlank() || openingText.trim() == "0") 0L else Money.parse(openingText) ?: return "প্রারম্ভিক নগদের অঙ্ক ঠিক নয়।"
        val id = d.books().insert(Book(name = name.trim().take(60), kind = if (kind == "shop") "shop" else "personal", openingMinor = opening, createdAt = System.currentTimeMillis()))
        selectBook(id)
        return null
    }

    suspend fun setOpening(id: Long, text: String): String? {
        val d = db ?: return "ডেটাবেস চালু নেই।"
        val book = d.books().byId(id) ?: return "খাতা পাওয়া যায়নি।"
        val minor = if (text.isBlank() || text.trim() == "0") 0L else Money.parse(text) ?: return "অঙ্ক ঠিক নয়।"
        d.books().update(book.copy(openingMinor = minor))
        return null
    }

    /** Returns an error message for the screen, or null when the entry was saved. */
    suspend fun addTxn(kind: String, amountText: String, category: String, party: String, note: String): String? {
        val d = db ?: return "ডেটাবেস চালু নেই।"
        val k = Kinds.normalize(kind) ?: return "ধরন বাছুন।"
        val minor = Money.parse(amountText) ?: return "সঠিক টাকার অঙ্ক লিখুন (যেমন ৫৫০ বা 1250.50)।"
        if (Kinds.needsParty(k) && party.isBlank()) return "কার সাথে লেনদেন তার নাম লিখুন।"
        d.txns().insert(Txn(ts = System.currentTimeMillis(), kind = k, amountMinor = minor, category = category.trim().ifEmpty { if (k == Kinds.EXPENSE) "অন্যান্য" else Kinds.label(k) }.take(40), note = note.trim().take(120), bookId = _activeBook.value, party = party.trim().take(60)))
        return null
    }

    /** Builds the professional PDF and/or Excel report of the month on screen; the files appear in the Documents tab. */
    fun generateReport(formats: Set<String>) {
        val st = _statement.value ?: return
        val book = _books.value.firstOrNull { it.id == _activeBook.value } ?: return
        val offset = _financeOffset.value
        val to = Finance.monthRange(offset).second
        viewModelScope.launch {
            _reportMessage.value = "রিপোর্ট বানানো হচ্ছে…"
            try {
                val files = FinanceReports.generate(app, app.documents, book, st, Finance.monthLabel(offset), "", formats, to)
                refreshDocuments()
                _reportMessage.value = "✅ তৈরি হয়েছে: " + files.joinToString(", ") + " (ডকুমেন্ট ট্যাবে আছে)"
            } catch (e: Exception) {
                _reportMessage.value = "রিপোর্ট বানানো যায়নি: " + e.javaClass.simpleName
            }
        }
    }

    fun clearReportMessage() { _reportMessage.value = null }

    // ---- The character on the home screen ----
    /** Uses the person's own photo for the hologram character's face (the phone finds the face; nothing leaves the phone). */
    fun setCharacterPhoto(uri: Uri) {
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { try { FaceCrop.fromUri(app, uri)?.also { CharacterStore.save(app, it.first) } } catch (e: Exception) { null } }
            if (r == null) { _characterMessage.value = "ছবিটা খোলা যায়নি। অন্য একটা ছবি বাছুন।"; return@launch }
            app.settings.bumpFace()
            app.settings.setHeroMode("photo")
            _characterMessage.value = if (r.second) "✅ আপনার ছবির হলোগ্রাম চালু হয়েছে।" else "ছবিতে মুখ খুঁজে পাইনি, তাই মাঝখান থেকে নেওয়া হয়েছে। মুখ সোজা সামনে থাকা সেলফি দিলে সবচেয়ে ভালো হয়।"
        }
    }

    fun resetCharacter() {
        CharacterStore.clear(app)
        app.settings.bumpFace()
        app.settings.setHeroMode("video")
        _characterMessage.value = "মূল চেহারা ফিরে এসেছে।"
    }

    fun clearCharacterMessage() { _characterMessage.value = null }

    fun deleteTxn(id: Long) { val d = db ?: return; viewModelScope.launch { d.txns().delete(id) } }

    fun setWatchNotify(id: Long, on: Boolean) {
        val d = db ?: return
        viewModelScope.launch { d.watch().siteById(id)?.let { d.watch().updateSite(it.copy(notify = on)) } }
    }

    fun markWatchSeen() { app.settings.setWatchSeenAt(System.currentTimeMillis()) }

    fun testNotification() { Notifier.showWatch(app, 7, "🔔 পরীক্ষা", "নোটিফিকেশন ঠিকভাবে কাজ করছে। নতুন আপডেট এলে এভাবেই দেখাবে।", null) }

    fun refreshKeys() { _keyList.value = app.router.providers() }

    fun removeKey(cfg: ProviderConfig) {
        app.router.removeKey(cfg.type, cfg.apiKey)
        refreshKeys()
        _chat.update { it.copy(hasProvider = app.router.hasProvider(), keys = keyCount()) }
    }

    /** Runs agent work with a visible clock, and lets the user stop it. */
    private fun launchWork(block: suspend () -> Unit) {
        sendJob = viewModelScope.launch {
            val ticker = launch {
                var s = 0
                while (true) { delay(1000); s++; _chat.update { it.copy(elapsedSec = s) } }
            }
            try {
                block()
            } catch (e: CancellationException) {
                _chat.update { it.copy(sending = false, status = null, elapsedSec = 0, notice = "থামানো হয়েছে।") }
                throw e
            } finally {
                ticker.cancel()
            }
        }
    }

    fun stop() { sendJob?.cancel(); if (app.settings.speakReplies.value) app.speaker.stop() }
    fun stopSpeaking() { app.speaker.stop() }

    fun send(text: String) = sendInternal(text, false)

    private fun sendInternal(text: String, force: Boolean) {
        val files = attached.toList()
        val typed = text.trim()
        val clean = typed.ifEmpty { if (files.isNotEmpty()) "এই ফাইল পড়ে সারাংশ দাও।" else "" }
        val cur = _chat.value
        if (clean.isEmpty() || cur.sending || cur.pending != null) return
        if (!force && SecretGuard.looksSecret(clean)) { _chat.update { it.copy(secretText = clean) }; return }
        if (app.settings.speakReplies.value) app.speaker.stop()
        attached.clear()
        hadImages = files.any { it.images.isNotEmpty() }
        _chat.update { it.copy(sending = true, error = null, status = "ভাবছি…", elapsedSec = 0, attachments = emptyList(), secretText = null) }
        launchWork {
            ready.await()
            record(Message(conversationId = cid ?: 0, role = "user", content = AttachmentFormat.stored(clean, files), createdAt = System.currentTimeMillis()))
            autoTitle(clean)
            if (clean.equals("/help", ignoreCase = true)) {
                record(Message(conversationId = cid ?: 0, role = "assistant", content = CommandLibrary.helpText(), createdAt = System.currentTimeMillis()))
                _chat.update { it.copy(sending = false, status = null, elapsedSec = 0) }
            } else {
                val stored = db?.let { d -> cid?.let { d.chat().lastMessages(it, 20).reversed() } } ?: localMessages.takeLast(20)
                val msgs = stored.map { ChatMsg(it.role, it.content) }.toMutableList()
                CommandLibrary.expand(clean)?.let { if (msgs.isNotEmpty()) msgs[msgs.lastIndex] = msgs.last().copy(content = it + AttachmentFormat.suffix(files)) }
                if (msgs.isNotEmpty() && hadImages) msgs[msgs.lastIndex] = msgs.last().copy(images = files.flatMap { it.images })
                val st = app.settings
                val persona = Persona.build(st.agentRole.value, st.agentTone.value, st.agentLength.value, st.customInstructions.value, com.sahachor.app.i18n.Languages.englishName(st.language.value))
                engine!!.extraContext = listOfNotNull(persona, projectContext()).joinToString("\n\n")
                handle(engine!!.run(msgs))
            }
        }
    }

    // ---- Secret guard ----
    fun dismissSecret() { _chat.update { it.copy(secretText = null) } }
    fun sendSecretAnyway() { val t = _chat.value.secretText ?: return; sendInternal(t, true) }

    /** Keeps the held-back message as an encrypted Vault note instead of sending it to an AI server. */
    fun saveSecretToVault() {
        val t = _chat.value.secretText ?: return
        _chat.update { it.copy(secretText = null) }
        val title = "নোট " + SimpleDateFormat("d MMM HH:mm", Locale.getDefault()).format(Date())
        val ok = addVaultNote(title, t)
        _chat.update { it.copy(notice = if (ok) "🔒 এনক্রিপ্টেড ভল্টে নোট হিসেবে রাখা হয়েছে (\"$title\")। AI-কে পাঠানো হয়নি।" else "ভল্ট চালু করা যায়নি, তাই রাখা যায়নি।") }
    }

    // ---- Attachments ----
    fun addAttachments(uris: List<Uri>) {
        viewModelScope.launch {
            for (u in uris.take(5)) {
                when (val r = AttachmentReader.read(app, u)) {
                    is AttachResult.Ok -> if (attached.size < 5) attached += r.file
                    is AttachResult.Fail -> _chat.update { it.copy(notice = r.message) }
                }
            }
            _chat.update { it.copy(attachments = attached.map { a -> a.name }) }
        }
    }

    fun removeAttachment(index: Int) {
        if (index in attached.indices) attached.removeAt(index)
        _chat.update { it.copy(attachments = attached.map { a -> a.name }) }
    }

    // ---- Chats and projects ----
    private fun projectContext(): String? {
        val pid = _activeConv.value?.projectId ?: return null
        val p = _projects.value.firstOrNull { it.id == pid } ?: return null
        return "Project \"${p.name}\": the user's standing instructions for every chat in this project (follow them):\n${p.instructions}"
    }

    private suspend fun autoTitle(first: String) {
        val d = db ?: return
        val id = cid ?: return
        val conv = d.chat().conversation(id) ?: return
        if (conv.title == DEFAULT_TITLE || conv.title == "প্রধান চ্যাট") {
            val title = first.lineSequence().firstOrNull().orEmpty().removePrefix("/").trim().take(40)
            if (title.isNotBlank()) { d.chat().rename(id, title); _activeConv.value = conv.copy(title = title) }
        }
    }

    fun openConversation(id: Long) {
        val d = db ?: return
        msgJob?.cancel()
        cid = id
        _chat.update { it.copy(error = null, notice = null, pending = null) }
        msgJob = viewModelScope.launch {
            _activeConv.value = d.chat().conversation(id)
            d.chat().messages(id).collect { list -> _chat.update { it.copy(messages = list) } }
        }
    }

    /** A fresh chat (an empty one is reused, so repeated taps do not pile up blank chats). */
    fun newChat(projectId: Long? = null) {
        viewModelScope.launch {
            ready.await()
            val d = db
            if (d == null) { localMessages.clear(); _chat.update { it.copy(messages = emptyList()) }; return@launch }
            val cur = cid
            if (cur != null && d.chat().messageCount(cur) == 0) {
                d.chat().setProject(cur, projectId)
                _activeConv.value = d.chat().conversation(cur)
                return@launch
            }
            openConversation(d.chat().insertConversation(Conversation(title = DEFAULT_TITLE, createdAt = System.currentTimeMillis(), projectId = projectId)))
        }
    }

    fun renameConversation(id: Long, title: String) {
        val t = title.trim().take(60)
        if (t.isEmpty()) return
        viewModelScope.launch { db?.chat()?.rename(id, t); if (id == cid) _activeConv.value = db?.chat()?.conversation(id) }
    }

    fun deleteConversation(id: Long) {
        val d = db ?: return
        viewModelScope.launch {
            d.chat().deleteMessagesOf(id); d.chat().deleteConversation(id)
            if (id == cid) {
                val next = d.chat().latestConversationId()
                if (next != null) openConversation(next) else openConversation(d.chat().insertConversation(Conversation(title = DEFAULT_TITLE, createdAt = System.currentTimeMillis())))
            }
        }
    }

    fun moveChatToProject(chatId: Long, projectId: Long?) {
        viewModelScope.launch { db?.chat()?.setProject(chatId, projectId); if (chatId == cid) _activeConv.value = db?.chat()?.conversation(chatId) }
    }

    fun createProject(name: String, instructions: String) {
        val d = db ?: return
        if (name.isBlank()) return
        viewModelScope.launch { d.projects().insert(Project(name = name.trim().take(60), instructions = instructions.trim().take(2000), createdAt = System.currentTimeMillis())) }
    }

    fun updateProject(p: Project, name: String, instructions: String) {
        val d = db ?: return
        if (name.isBlank()) return
        viewModelScope.launch { d.projects().update(p.copy(name = name.trim().take(60), instructions = instructions.trim().take(2000))); _activeConv.value = cid?.let { d.chat().conversation(it) } }
    }

    fun deleteProject(id: Long) {
        val d = db ?: return
        viewModelScope.launch { d.chat().clearProject(id); d.projects().delete(id); _activeConv.value = cid?.let { d.chat().conversation(it) } }
    }

    fun searchChats(q: String) {
        val d = db ?: return
        val query = q.trim()
        if (query.length < 2) { _searchHits.value = emptyList(); return }
        viewModelScope.launch {
            val like = "%" + query.replace("%", "").replace("_", "") + "%"
            val titles = _conversations.value.associate { it.id to it.title }
            _searchHits.value = d.chat().searchMessages(like).map { m ->
                val shown = AttachmentFormat.display(m.content)
                val at = shown.indexOf(query, ignoreCase = true).coerceAtLeast(0)
                val from = (at - 30).coerceAtLeast(0)
                SearchHit(m.conversationId, titles[m.conversationId] ?: "চ্যাট", shown.substring(from, minOf(shown.length, from + 110)).replace("\n", " "))
            }.distinctBy { it.conversationId to it.snippet }
        }
    }

    fun confirm(approved: Boolean) {
        val p = _chat.value.pending ?: return
        _chat.update { it.copy(pending = null, sending = true, status = "কাজ করছি…", elapsedSec = 0) }
        launchWork { handle(engine!!.resume(p, approved)) }
    }

    private suspend fun handle(step: AgentStep) {
        _chat.update { it.copy(status = null, elapsedSec = 0) }
        when (step) {
            is AgentStep.Reply -> {
                val shown = ReplyGuard.clean(step.text)
                record(Message(conversationId = cid ?: 0, role = "assistant", content = shown, createdAt = System.currentTimeMillis()))
                _chat.update { it.copy(sending = false, notice = null, hasProvider = app.router.hasProvider(), keys = keyCount()) }
                if (app.settings.speakReplies.value) app.speaker.speak(shown, com.sahachor.app.i18n.Languages.voiceTag(app.settings.voiceLang.value, app.settings.language.value))
            }
            is AgentStep.Confirm -> _chat.update { it.copy(sending = false, pending = step.pending) }
            is AgentStep.Failed -> _chat.update { it.copy(sending = false, error = step.error, hasProvider = app.router.hasProvider(), keys = keyCount(), notice = if (hadImages) "ছবি বা PDF পড়তে Gemini, OpenAI বা Claude-এর কী লাগে (Groq ও DeepSeek ছবি পড়ে না)।" else it.notice) }
        }
        refreshKeys()
        refreshDocuments()
    }

    private suspend fun record(m: Message) {
        val d = db; val id = cid
        if (d != null && id != null) d.chat().insertMessage(m) else { localMessages += m; _chat.update { it.copy(messages = localMessages.toList()) } }
    }

    /** Deletes every chat and starts one fresh empty chat. */
    fun clearChat() {
        viewModelScope.launch {
            ready.await()
            localMessages.clear()
            val d = db
            if (d != null) {
                d.chat().clearMessages(); d.chat().clearConversations()
                openConversation(d.chat().insertConversation(Conversation(title = DEFAULT_TITLE, createdAt = System.currentTimeMillis())))
            } else {
                _chat.update { it.copy(messages = emptyList()) }
            }
            _chat.update { it.copy(error = null, notice = null) }
        }
    }

    fun refreshDocuments() {
        viewModelScope.launch {
            _documents.value = withContext(Dispatchers.IO) { app.documents.list().map { DocItem(it.name, it.length() / 1024 + 1, it.lastModified()) } }
        }
    }

    fun zipAll() { viewModelScope.launch(Dispatchers.IO) { app.documents.zip("LIFE_EASY_files", null); refreshDocuments() } }
    fun uriFor(name: String): Uri? = app.documents.uriFor(name)
    fun deleteDocument(name: String) { viewModelScope.launch(Dispatchers.IO) { app.documents.delete(name); refreshDocuments() } }

    // ---- Vault ----
    fun refreshVault() {
        viewModelScope.launch { _vaultItems.value = withContext(Dispatchers.IO) { app.vault?.list().orEmpty() } }
    }

    fun vaultReady(): Boolean = app.vault != null

    fun lockVault() {
        app.session.lockVault()
        viewModelScope.launch(Dispatchers.IO) { app.vault?.wipeTemp() }
    }

    fun clearVaultMessage() { _vaultMessage.value = null }

    /** A secure note is a small encrypted text file inside the Vault (name ends with .note.txt). */
    fun addVaultNote(title: String, text: String): Boolean {
        val vault = app.vault ?: return false
        return try {
            vault.add(title.trim().ifEmpty { "নোট" }.take(60) + ".note.txt", "text/plain", text.toByteArray(Charsets.UTF_8))
            refreshVault(); true
        } catch (e: Exception) { false }
    }

    fun readVaultNote(id: String, onText: (String?) -> Unit) {
        viewModelScope.launch {
            val t = withContext(Dispatchers.IO) { app.vault?.readBytes(id)?.toString(Charsets.UTF_8) }
            onText(t)
        }
    }

    fun importToVault(uri: Uri) {
        val vault = app.vault ?: run { _vaultMessage.value = "ভল্ট চালু করা যায়নি।"; return }
        viewModelScope.launch {
            _vaultMessage.value = withContext(Dispatchers.IO) {
                try {
                    val cr = app.contentResolver
                    val name = cr.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(0) else null } ?: "file"
                    val mime = cr.getType(uri) ?: VaultNames.mimeFor(name)
                    val data = cr.openInputStream(uri)?.use { readLimited(it, VaultStore.MAX_BYTES) }
                    if (data == null) "ফাইল পড়া যায়নি, অথবা ২৫ MB-এর বেশি বড়।"
                    else { vault.add(name, mime, data); "\"$name\" ভল্টে এনক্রিপ্ট হয়ে রাখা হয়েছে।" }
                } catch (e: Exception) { "ফাইল রাখা যায়নি। (${e.javaClass.simpleName})" }
            }
            refreshVault()
        }
    }

    /** Encrypts a generated document into the vault and removes the plain copy. */
    fun moveDocumentToVault(name: String) {
        val vault = app.vault ?: run { _vaultMessage.value = "ভল্ট চালু করা যায়নি।"; return }
        viewModelScope.launch {
            _vaultMessage.value = withContext(Dispatchers.IO) {
                try {
                    val f = app.documents.fileOf(name)
                    if (f == null) "ফাইল পাওয়া যায়নি।"
                    else {
                        vault.add(f.name, VaultNames.mimeFor(f.name), f.readBytes())
                        app.documents.delete(f.name)
                        "\"${f.name}\" ভল্টে সরানো হয়েছে। এখন শুধু আনলক করে দেখা যাবে।"
                    }
                } catch (e: Exception) { "ভল্টে রাখা যায়নি। (${e.javaClass.simpleName})" }
            }
            refreshDocuments(); refreshVault()
        }
    }

    /** Decrypts one vault file to a temporary copy and hands back a content URI for a viewer app. */
    fun prepareVaultOpen(item: VaultItem, done: (Uri?) -> Unit) {
        val vault = app.vault
        if (vault == null) { done(null); return }
        viewModelScope.launch {
            val uri = withContext(Dispatchers.IO) { vault.exportTemp(item.id)?.let { vault.uriFor(it) } }
            if (uri == null) _vaultMessage.value = "ফাইল খোলা যায়নি।"
            done(uri)
        }
    }

    fun deleteFromVault(id: String) {
        val vault = app.vault ?: return
        viewModelScope.launch {
            withContext(Dispatchers.IO) { try { vault.delete(id) } catch (e: Exception) { /* keeps the file if the index cannot be read */ } }
            refreshVault()
        }
    }

    fun toggleTask(t: TaskItem) {
        val d = db ?: return
        viewModelScope.launch {
            val done = !t.done
            d.tasks().update(t.copy(done = done))
            if (done) app.scheduler.cancel(t.id)
            else t.dueAt?.takeIf { it > System.currentTimeMillis() }?.let { app.scheduler.schedule(t.id, t.title, it) }
        }
    }

    fun deleteMemory(id: Long) { val d = db ?: return; viewModelScope.launch { d.memory().delete(id) } }

    private companion object { const val DEFAULT_TITLE = "নতুন চ্যাট" }
}
