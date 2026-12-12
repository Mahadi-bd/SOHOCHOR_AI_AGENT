package com.sahachor.app

import android.app.Application
import com.sahachor.app.billing.BillingManager
import com.sahachor.app.core.AppSettings
import com.sahachor.app.core.SecretStore
import com.sahachor.app.core.SessionLock
import com.sahachor.app.docs.Entitlements
import com.sahachor.app.voice.Speaker
import com.sahachor.app.watch.WatchScheduler
import com.sahachor.app.vault.VaultCrypto
import com.sahachor.app.vault.VaultKeys
import com.sahachor.app.vault.VaultStore
import com.sahachor.app.data.AppDatabase
import com.sahachor.app.docs.DocumentStore
import com.sahachor.app.llm.KeySetup
import com.sahachor.app.llm.LlmRouter
import com.sahachor.app.reminders.Notifier
import com.sahachor.app.reminders.ReminderScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch

class SahachorApp : Application() {
    /** True while one of our screens is visible (used to avoid duplicate notifications). */
    @Volatile var inForeground = false
    private var startedScreens = 0

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    lateinit var secrets: SecretStore; private set
    lateinit var router: LlmRouter; private set
    lateinit var scheduler: ReminderScheduler; private set
    /** The encrypted DB opens in the background (SQLCipher key derivation is slow); null means it could not be opened. */
    lateinit var dbDeferred: Deferred<AppDatabase?>; private set
    val keySetup = KeySetup()
    val documents by lazy { DocumentStore(this) }
    val settings by lazy { AppSettings(this) }
    val session = SessionLock()
    val speaker by lazy { Speaker(this) }
    val billing by lazy { BillingManager(this) }
    /** null if the Keystore is unusable on this phone; the Vault screen then explains it. */
    val vault: VaultStore? by lazy { try { VaultStore(this, VaultCrypto(VaultKeys.keystoreKey())) } catch (e: Exception) { null } }

    override fun onCreate() {
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: android.app.Activity) { startedScreens++; inForeground = true }
            override fun onActivityStopped(activity: android.app.Activity) { startedScreens = maxOf(0, startedScreens - 1); if (startedScreens == 0) inForeground = false }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
        super.onCreate()
        secrets = SecretStore(this)
        router = LlmRouter(secrets)
        scheduler = ReminderScheduler(this)
        Notifier.ensureChannel(this)
        com.sahachor.app.i18n.Translator.init(this, router, appScope, settings.language.value)
        try { WatchScheduler.ensurePeriodic(this) } catch (e: Exception) { /* background checks are optional */ }
        // The paid tier is remembered (encrypted) so documents stay unbranded offline; Play Billing confirms it again on every start.
        Entitlements.set(secrets.get("pro_v1") == "1")
        appScope.launch { Entitlements.proState.collect { secrets.put("pro_v1", if (it) "1" else "0") } }
        android.os.Handler(android.os.Looper.getMainLooper()).post { try { billing.start() } catch (e: Exception) { /* Play Store missing: the app runs without the paid tier */ } }
        appScope.launch { try { java.io.File(cacheDir, "vault_tmp").deleteRecursively() } catch (e: Exception) { /* nothing to clean */ } } // decrypted temp copies never survive a restart
        dbDeferred = appScope.async { AppDatabase.open(this@SahachorApp, secrets.databasePassphrase()) }
    }
}
