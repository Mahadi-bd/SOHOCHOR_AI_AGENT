package com.sahachor.app.core

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow

/** Non-secret preferences (colours, switches). API keys and vault data never go through here. */
class AppSettings(ctx: Context) {
    private val prefs = ctx.applicationContext.getSharedPreferences("settings", Context.MODE_PRIVATE)

    val themeMode = MutableStateFlow(prefs.getString("theme2", "obsidian") ?: "obsidian") // obsidian | neon | grove | light | system
    val docTheme = MutableStateFlow(prefs.getString("doc_theme", "auto") ?: "auto")    // auto | blue | green | ...
    val appLock = MutableStateFlow(prefs.getBoolean("app_lock", false))
    val secureScreen = MutableStateFlow(prefs.getBoolean("secure_screen", false))
    val agentRole = MutableStateFlow(prefs.getString("agent_role", "auto") ?: "auto")
    val agentTone = MutableStateFlow(prefs.getString("agent_tone", "auto") ?: "auto")
    val agentLength = MutableStateFlow(prefs.getString("agent_length", "auto") ?: "auto")
    val customInstructions = MutableStateFlow(prefs.getString("custom_instructions", "") ?: "")
    val language = MutableStateFlow(prefs.getString("app_language", "bn") ?: "bn")
    val tickerEnabled = MutableStateFlow(prefs.getBoolean("ticker_enabled", true))   // moving news strip at the top of the app
    val popupEnabled = MutableStateFlow(prefs.getBoolean("popup_enabled", false))   // pop-up window for new finds
    val heroMode = MutableStateFlow(when (prefs.getString("hero_mode", "video")) { "off" -> "off"; "photo", "light" -> "photo"; else -> "video" }) // video | photo | off
    val heroAutoRotate = MutableStateFlow(prefs.getBoolean("hero_auto_rotate", true))
    val faceVersion = MutableStateFlow(prefs.getInt("face_version", 0))                    // changes when the character photo changes
    val financeBook = MutableStateFlow(prefs.getLong("finance_book", 1L))
    val watchSeenAt = MutableStateFlow(prefs.getLong("watch_seen_at", 0L))
    val voiceAutoSend = MutableStateFlow(prefs.getBoolean("voice_auto_send", true))   // send the sentence as soon as speaking ends
    val speakReplies = MutableStateFlow(prefs.getBoolean("speak_replies", false))     // read answers aloud
    val voiceLang = MutableStateFlow(prefs.getString("voice_lang2", "auto") ?: "auto") // auto (follow the app language) or a language tag such as bn-BD

    fun setThemeMode(v: String) { prefs.edit().putString("theme2", v).apply(); themeMode.value = v }
    fun setDocTheme(v: String) { prefs.edit().putString("doc_theme", v).apply(); docTheme.value = v }
    fun setAppLock(v: Boolean) { prefs.edit().putBoolean("app_lock", v).apply(); appLock.value = v }
    fun setAgentRole(v: String) { prefs.edit().putString("agent_role", v).apply(); agentRole.value = v }
    fun setAgentTone(v: String) { prefs.edit().putString("agent_tone", v).apply(); agentTone.value = v }
    fun setAgentLength(v: String) { prefs.edit().putString("agent_length", v).apply(); agentLength.value = v }
    fun setCustomInstructions(v: String) { val t = v.take(600); prefs.edit().putString("custom_instructions", t).apply(); customInstructions.value = t }
    fun setLanguage(v: String) { prefs.edit().putString("app_language", v).apply(); language.value = v }
    fun setTickerEnabled(v: Boolean) { prefs.edit().putBoolean("ticker_enabled", v).apply(); tickerEnabled.value = v }
    fun setPopupEnabled(v: Boolean) { prefs.edit().putBoolean("popup_enabled", v).apply(); popupEnabled.value = v }
    fun setHeroMode(v: String) { prefs.edit().putString("hero_mode", v).apply(); heroMode.value = v }
    fun setHeroAutoRotate(v: Boolean) { prefs.edit().putBoolean("hero_auto_rotate", v).apply(); heroAutoRotate.value = v }
    fun bumpFace() { val n = faceVersion.value + 1; prefs.edit().putInt("face_version", n).apply(); faceVersion.value = n }
    fun setFinanceBook(v: Long) { prefs.edit().putLong("finance_book", v).apply(); financeBook.value = v }
    fun setWatchSeenAt(v: Long) { prefs.edit().putLong("watch_seen_at", v).apply(); watchSeenAt.value = v }
    fun setVoiceAutoSend(v: Boolean) { prefs.edit().putBoolean("voice_auto_send", v).apply(); voiceAutoSend.value = v }
    fun setSpeakReplies(v: Boolean) { prefs.edit().putBoolean("speak_replies", v).apply(); speakReplies.value = v }
    fun setVoiceLang(v: String) { prefs.edit().putString("voice_lang2", v).apply(); voiceLang.value = v }
    fun setSecureScreen(v: Boolean) { prefs.edit().putBoolean("secure_screen", v).apply(); secureScreen.value = v }
}

/** What is unlocked right now. Everything locks again when the app goes to the background (unless a file viewer was just opened). */
class SessionLock {
    val vaultUnlocked = MutableStateFlow(false)
    val appLocked = MutableStateFlow(false)
    @Volatile var backgroundedAt: Long = 0L
    @Volatile var skipLockUntil: Long = 0L

    fun lockVault() { vaultUnlocked.value = false }

    /** Call right before opening another app (a file picker or viewer) so that leaving our screen does not lock the vault. */
    fun holdLock(forMillis: Long = 8_000L) { skipLockUntil = android.os.SystemClock.elapsedRealtime() + forMillis }
}

enum class BioStatus { OK, NONE_ENROLLED, NO_HARDWARE, UNAVAILABLE }

/** Fingerprint/face, with the phone's PIN, pattern or password as the fallback, through the system's own secure prompt. */
object Biometrics {
    private val authenticators = BiometricManager.Authenticators.BIOMETRIC_WEAK or BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun status(ctx: Context): BioStatus = when (BiometricManager.from(ctx).canAuthenticate(authenticators)) {
        BiometricManager.BIOMETRIC_SUCCESS -> BioStatus.OK
        BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED -> BioStatus.NONE_ENROLLED
        BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE -> BioStatus.NO_HARDWARE
        else -> BioStatus.UNAVAILABLE
    }

    fun message(s: BioStatus): String = when (s) {
        BioStatus.OK -> ""
        BioStatus.NONE_ENROLLED -> "ফোনে আঙুলের ছাপ বা স্ক্রিন লক (পিন/প্যাটার্ন/পাসওয়ার্ড) সেট করা নেই। ফোনের সেটিংসে গিয়ে সেট করে আবার আসুন।"
        BioStatus.NO_HARDWARE -> "এই ফোনে আঙুলের ছাপ বা স্ক্রিন লক যাচাইয়ের সুবিধা নেই।"
        BioStatus.UNAVAILABLE -> "এখন যাচাই চালু করা যাচ্ছে না। একটু পরে চেষ্টা করুন।"
    }

    fun prompt(activity: FragmentActivity, title: String, subtitle: String, onResult: (Boolean) -> Unit) {
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onResult(true) }
            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) { onResult(false) }
        }
        val info = BiometricPrompt.PromptInfo.Builder().setTitle(title).setSubtitle(subtitle).setAllowedAuthenticators(authenticators).build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), callback).authenticate(info)
    }
}
