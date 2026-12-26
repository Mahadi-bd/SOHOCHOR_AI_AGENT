package com.sahachor.app.ui

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.sahachor.app.i18n.Languages
import com.sahachor.app.i18n.Translator
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewmodel.compose.viewModel
import com.sahachor.app.SahachorApp
import com.sahachor.app.core.BioStatus
import com.sahachor.app.core.Biometrics
import kotlinx.coroutines.launch

/** FragmentActivity (not just ComponentActivity) because the system fingerprint prompt needs it. */
class MainActivity : FragmentActivity() {
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { /* reminders still saved if denied */ }
    private lateinit var app: SahachorApp

    /** Blocks screenshots and screen recording of this app when the user asks for it in Settings. */
    fun applySecure(on: Boolean) {
        if (on) window.setFlags(WindowManager.LayoutParams.FLAG_SECURE, WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        app = application as SahachorApp
        applySecure(app.settings.secureScreen.value)
        if (app.settings.appLock.value && Biometrics.status(this) == BioStatus.OK) app.session.appLocked.value = true
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            notifPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        setContent {
            val mode by app.settings.themeMode.collectAsState()
            val lang by app.settings.language.collectAsState()
            LaunchedEffect(lang) { if (Translator.current != lang) Translator.setLanguage(lang) }
            val layoutDir = if (Languages.byCode(lang).rtl) LayoutDirection.Rtl else LayoutDirection.Ltr
            val look = when (mode) { "light" -> "light"; "grove" -> "grove"; "system" -> if (isSystemInDarkTheme()) "neon" else "light"; else -> "neon" } // "neon" and the old "dark" both mean the neon look
            val scheme = when (look) { "light" -> lightColorScheme(); "grove" -> groveScheme(); else -> neonScheme() }
            CompositionLocalProvider(LocalPalette provides (if (look == "grove") grovePalette else neonPalette), LocalLayoutDirection provides layoutDir) {
            MaterialTheme(colorScheme = scheme) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background, contentColor = MaterialTheme.colorScheme.onBackground) {
                    val vm: MainViewModel = viewModel(factory = object : ViewModelProvider.Factory {
                        @Suppress("UNCHECKED_CAST")
                        override fun <T : ViewModel> create(modelClass: Class<T>): T = MainViewModel(app) as T
                    })
                    val locked by app.session.appLocked.collectAsState()
                    var onboarding by rememberSaveable { mutableStateOf(!app.router.hasProvider()) }
                    var tab by rememberSaveable { mutableStateOf(0) } // 0 chat, 1 tasks, 2 documents, 3 vault, 4 settings, 5 memory (inside settings)
                    var splashDone by rememberSaveable { mutableStateOf(false) }
                    var homeSection by rememberSaveable { mutableStateOf(0) } // 0 updates, 1 tasks, 2 sites
                    val unseen by vm.unseenWatchItems.collectAsState()
                    val tickerOn by app.settings.tickerEnabled.collectAsState()
                    val popupOn by app.settings.popupEnabled.collectAsState()
                    var popupCount by rememberSaveable { mutableStateOf(0) }
                    LaunchedEffect(unseen.size) { if (unseen.isEmpty()) popupCount = 0 }
                    LaunchedEffect(tab) { if (tab != 3) vm.lockVault() } // leaving the vault locks it again

                    if (popupOn && splashDone && !locked && tab != 1 && unseen.size > popupCount) {
                        AlertDialog(
                            onDismissRequest = { popupCount = unseen.size },
                            title = { Text("🔔 ${unseen.size}টি নতুন আপডেট") },
                            text = { Column { unseen.take(5).forEach { Text("• " + (it.subject ?: it.title).take(90), style = MaterialTheme.typography.bodyMedium) } } },
                            confirmButton = { TextButton(onClick = { popupCount = unseen.size; homeSection = 0; tab = 1 }) { Text("দেখুন") } },
                            dismissButton = { TextButton(onClick = { popupCount = unseen.size }) { Text("পরে") } },
                        )
                    }
                    AppBackground {
                    if (!splashDone) {
                        Splash { splashDone = true }
                    } else if (locked) {
                        LockScreen(vm)
                    } else {
                        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
                            if (tickerOn && !onboarding && unseen.isNotEmpty() && !(tab == 1 && homeSection == 0)) {
                                NewsTicker(unseen.take(8).map { (it.subject ?: it.title).take(110) }, onOpen = { homeSection = 0; tab = 1 }, onClose = { vm.markWatchSeen() })
                            }
                            Box(Modifier.weight(1f)) {
                                if (onboarding) OnboardingScreen(vm) { onboarding = false }
                                else when (tab) {
                                    0 -> ChatScreen(vm, onAddKey = { vm.resetSetup(); onboarding = true }, onOpenHome = { homeSection = it; tab = 1 })
                                    1 -> HomeHub(vm, homeSection) { homeSection = it }
                                    2 -> DocumentsScreen(vm)
                                    3 -> VaultScreen(vm)
                                    4 -> SettingsScreen(vm, onAddKey = { vm.resetSetup(); onboarding = true }, onOpenMemory = { tab = 5 })
                                    else -> Column(Modifier.fillMaxSize()) {
                                        TextButton(onClick = { tab = 4 }) { Text("← সেটিংসে ফিরুন") }
                                        Box(Modifier.weight(1f)) { MemoryScreen(vm) }
                                    }
                                }
                            }
                            if (!onboarding) NavigationBar(windowInsets = WindowInsets(0, 0, 0, 0), containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f)) {
                                listOf("💬" to "চ্যাট", "🏠" to "হোম", "📄" to "ডকুমেন্ট", "🔒" to "ভল্ট", "⚙️" to "সেটিংস").forEachIndexed { i, (icon, label) ->
                                    NavigationBarItem(selected = tab == i || (i == 4 && tab == 5), onClick = { tab = i }, icon = { Text(icon) }, label = { Text(label) })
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

    override fun onStop() {
        super.onStop()
        val now = SystemClock.elapsedRealtime()
        app.session.backgroundedAt = now
        if (now >= app.session.skipLockUntil) { // not just opening a file picker or viewer
            app.session.lockVault()
            app.appScope.launch { app.vault?.wipeTemp() }
        }
    }

    override fun onStart() {
        super.onStart()
        val s = app.session
        val away = SystemClock.elapsedRealtime() - s.backgroundedAt
        if (app.settings.appLock.value && s.backgroundedAt != 0L && away > 30_000L && Biometrics.status(this) == BioStatus.OK) s.appLocked.value = true
    }
}
