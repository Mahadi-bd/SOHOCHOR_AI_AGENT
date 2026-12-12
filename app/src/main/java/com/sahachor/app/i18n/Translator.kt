package com.sahachor.app.i18n

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import com.sahachor.app.llm.ChatMsg
import com.sahachor.app.llm.Chatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * The app's language. Bengali is the source language and English is built in (assets/i18n/en.json).
 * Any other language is translated once, in batches, with the user's own AI key and saved on the phone, so it works offline afterwards.
 */
object Translator {
    private var appCtx: Context? = null
    private var chatter: Chatter? = null
    private var scope: CoroutineScope? = null
    private var keys: List<String> = emptyList()
    private var core = TranslationCore(emptyList())
    private val main = Handler(Looper.getMainLooper())
    private val memo = HashMap<String, String>()
    private var job: Job? = null

    @Volatile private var dict: Map<String, String> = emptyMap()
    var current = "bn"
        private set

    /** Read by every text on screen, so screens redraw when translations arrive. */
    val version = mutableIntStateOf(0)
    /** Translation progress (done, total) while an AI translation runs. */
    val progress = mutableStateOf<Pair<Int, Int>?>(null)
    val status = mutableStateOf<String?>(null)

    fun init(context: Context, chat: Chatter, appScope: CoroutineScope, language: String) {
        appCtx = context.applicationContext
        chatter = chat
        scope = appScope
        keys = readJsonArray("i18n/keys.json")
        core = TranslationCore(keys)
        setLanguage(language)
    }

    private fun readText(path: String): String? = try { appCtx?.assets?.open(path)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } } catch (e: Exception) { null }

    private fun readJsonArray(path: String): List<String> = try {
        val a = JSONArray(readText(path) ?: "[]")
        List(a.length()) { a.getString(it) }
    } catch (e: Exception) { emptyList() }

    private fun readJsonMap(text: String?): Map<String, String> = try {
        val o = JSONObject(text ?: "{}")
        o.keys().asSequence().associateWith { o.getString(it) }
    } catch (e: Exception) { emptyMap() }

    private fun cacheFile(code: String): File? = appCtx?.let { File(File(it.filesDir, "i18n").apply { mkdirs() }, "$code.json") }

    fun setLanguage(code: String) {
        current = code
        dict = when (code) {
            "bn" -> emptyMap()
            "en" -> readJsonMap(readText("i18n/en.json"))
            else -> readJsonMap(cacheFile(code)?.takeIf { it.exists() }?.readText(Charsets.UTF_8))
        }
        runCatching { Locale.setDefault(Locale.forLanguageTag(code)) }
        bump()
        job?.cancel()
        progress.value = null
        status.value = null
        if (code != "bn" && code != "en") translateMissing(code)
    }

    private fun bump() { main.post { memo.clear(); version.intValue++ } }

    /** The text in the current language. */
    fun tr(s: String): String {
        version.intValue // makes the caller redraw when translations change
        if (s.isEmpty()) return s
        memo[s]?.let { return it }
        val out = if (current == "bn") TranslationCore.bengaliDigits(s) else core.translate(s, dict)
        if (memo.size < 4000) memo[s] = out
        return out
    }

    fun retry() { if (current != "bn" && current != "en") translateMissing(current) }

    private fun translateMissing(code: String) {
        val ch = chatter ?: return
        val sc = scope ?: return
        val missing = keys.filter { it !in dict && !TranslationCore.isInternal(it) }
        if (missing.isEmpty()) return
        progress.value = Pair(0, missing.size)
        job = sc.launch(Dispatchers.IO) {
            val name = Languages.englishName(code)
            val result = dict.toMutableMap()
            var done = 0
            var failed = 0
            for (batch in missing.chunked(40)) {
                val out = translateBatch(ch, name, batch)
                if (out == null) failed++ else {
                    batch.forEachIndexed { i, k -> if (out[i].isNotBlank() && out[i].split("{#}").size == k.split("{#}").size) result[k] = out[i] }
                    dict = result.toMap()
                    cacheFile(code)?.writeText(JSONObject(result as Map<*, *>).toString(), Charsets.UTF_8)
                    bump()
                }
                done += batch.size
                main.post { progress.value = Pair(done, missing.size) }
            }
            main.post {
                progress.value = null
                status.value = if (failed > 0) "Some texts could not be translated. Check that an AI key works, then tap \"Translate again\"." else null
            }
        }
    }

    private suspend fun translateBatch(ch: Chatter, language: String, batch: List<String>): List<String>? {
        val prompt = "Translate these mobile app UI texts from Bengali into $language. Keep emojis, symbols, punctuation, line breaks and every placeholder {#} exactly as in the source and in the same order. " +
            "Use short, natural app wording. Return ONLY a JSON array of exactly ${batch.size} strings in the same order, nothing else.\n" + JSONArray(batch).toString()
        val reply = ch.chat("You are a precise software localisation translator. Output only JSON.", listOf(ChatMsg("user", prompt))).getOrNull() ?: return null
        return try {
            val a = JSONArray(reply.substring(reply.indexOf('['), reply.lastIndexOf(']') + 1))
            if (a.length() != batch.size) null else List(a.length()) { a.optString(it) }
        } catch (e: Exception) { null }
    }
}
