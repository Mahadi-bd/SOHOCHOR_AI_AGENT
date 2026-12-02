package com.sahachor.app.watch

import android.content.Context
import com.sahachor.app.data.WatchDao
import com.sahachor.app.data.WatchItem
import com.sahachor.app.data.WatchLog
import com.sahachor.app.data.WatchSite
import com.sahachor.app.llm.ChatMsg
import com.sahachor.app.llm.Chatter

data class CheckSummary(val candidates: Int, val announced: Int, val baseline: Boolean, val problem: String?, val message: String)

/**
 * The Web Watcher. For a site: read the page (and its "next" pages), find documents, remember what is already there,
 * and for anything new read it with the user's own AI key and send a notification.
 * The first scan only memorises what exists (silent), so the user is not flooded with old documents.
 * Every check writes a plain-language line to the watch log, so the user can always see what really happened.
 */
class WatchEngine(
    private val ctx: Context,
    private val dao: WatchDao,
    private val chatter: Chatter,
    private val notify: (title: String, text: String, url: String?, id: Int) -> Unit,
    private val progress: (siteId: Long, text: String) -> Unit = { _, _ -> },
) {
    class Crawl(val links: List<Link>, val pages: Int, val usedBrowser: Boolean, val error: String?)

    private suspend fun log(siteId: Long, ok: Boolean, message: String) {
        if (siteId <= 0) return
        dao.insertLog(WatchLog(siteId = siteId, ts = System.currentTimeMillis(), ok = ok, message = message))
        dao.pruneLogs(siteId)
    }

    /** Follows "next" links on the same site for up to maxPages pages. */
    suspend fun crawl(startUrl: String, maxPages: Int, siteId: Long = 0L): Crawl {
        val all = LinkedHashMap<String, Link>()
        val seen = mutableSetOf<String>()
        var next: String? = startUrl
        var pages = 0
        var usedBrowser = false
        var error: String? = null
        while (pages < maxPages) {
            val current = next ?: break
            if (!seen.add(current)) break
            progress(siteId, "পেজ ${pages + 1} পড়ছি…")
            val (html, why) = SiteFetcher.htmlWithReason(current)
            var parsed: Parsed? = html?.let { LinkExtractor.parse(it, current) }
            if (pages == 0 && html == null) error = why
            if (pages == 0 && (parsed == null || parsed.links.size < 3)) {
                progress(siteId, "ব্রাউজারে খুলছি (JavaScript পেজ হতে পারে)…")
                val rendered = PageRenderer.render(ctx, current)?.let { LinkExtractor.parse(it, current) }
                if (rendered != null && rendered.links.size > (parsed?.links?.size ?: 0)) { parsed = rendered; usedBrowser = true; error = null }
            }
            val page = parsed ?: break
            page.links.forEach { all.putIfAbsent(it.url, it) }
            pages++
            next = page.next?.takeIf { LinkRules.sameHost(startUrl, it) }
        }
        return Crawl(all.values.toList(), pages, usedBrowser, if (pages == 0) (error ?: "পেজ পড়া যায়নি") else null)
    }

    private suspend fun analyze(goal: String, title: String, bytes: ByteArray): Analysis? {
        val prompt = AnalysisParser.prompt(goal, title)
        val message: ChatMsg? = when (DocSniffer.kind(bytes)) {
            DocKind.PDF -> PdfPages.renderJpegs(ctx, bytes).takeIf { it.isNotEmpty() }?.let { ChatMsg("user", prompt, it) }
            DocKind.DOCX -> DocxText.extract(bytes).takeIf { it.isNotBlank() }?.let { ChatMsg("user", prompt + "\n\nটেক্সট:\n" + it) }
            DocKind.OTHER -> null
        }
        if (message == null) return null
        val reply = chatter.chat("তুমি নির্ভুল ডকুমেন্ট বিশ্লেষক। শুধু JSON দাও।", listOf(message)).getOrNull() ?: return null
        return AnalysisParser.parse(reply)
    }

    suspend fun checkSite(site: WatchSite): CheckSummary {
        val now = System.currentTimeMillis()
        val crawl = crawl(site.url, MAX_PAGES, site.id)
        if (crawl.pages == 0) {
            val msg = "❌ সাইট পড়া যায়নি: ${crawl.error}"
            log(site.id, false, msg)
            dao.updateSite(site.copy(lastChecked = now))
            return CheckSummary(0, 0, false, crawl.error, msg)
        }
        if (crawl.links.isEmpty()) {
            val msg = "❌ পেজ খোলা গেছে কিন্তু কোনো লিংক পাওয়া যায়নি (পেজটা হয়তো লগইন বা ক্যাপচা চায়)"
            log(site.id, false, msg)
            dao.updateSite(site.copy(lastChecked = now))
            return CheckSummary(0, 0, false, "no links", msg)
        }
        val candidates = LinkRules.candidates(crawl.links, LinkRules.parseKeywords(site.keywords))
        val known = dao.knownUrls(site.id).toSet()
        val fresh = candidates.filter { it.url !in known }
        val how = "${crawl.pages}টি পেজ" + if (crawl.usedBrowser) " (ব্রাউজারে)" else ""

        if (!site.baselined) {
            for (link in fresh) {
                dao.insertItem(WatchItem(siteId = site.id, url = link.url, title = LinkRules.titleFor(link), subject = null, itemDate = null, summary = null, discoveredAt = now, notified = true, baseline = true))
            }
            dao.updateSite(site.copy(baselined = true, lastChecked = now))
            val msg = "✅ প্রথম স্ক্যান: $how পড়া হয়েছে · মোট লিংক ${crawl.links.size} · ${fresh.size}টি ফাইল/মিল মনে রাখা হলো। এখন থেকে শুধু নতুন কিছু এলে জানাবে।"
            log(site.id, true, msg)
            return CheckSummary(candidates.size, 0, true, null, msg)
        }

        var announced = 0
        var noSummary = 0
        val batch = fresh.take(MAX_NEW_PER_RUN) // the rest stay unseen and are picked up on the next run
        batch.forEachIndexed { i, link ->
            progress(site.id, "নতুন ফাইল পড়ছি (${i + 1}/${batch.size})…")
            val title = LinkRules.titleFor(link)
            val bytes = if (LinkRules.isDocument(link.url)) SiteFetcher.download(link.url) else null
            val analysis = bytes?.let { analyze(site.goal, title, it) }
            if (analysis == null) noSummary++
            val notRelevant = analysis?.relevant == false
            val item = WatchItem(
                siteId = site.id, url = link.url, title = title, subject = analysis?.subject, itemDate = analysis?.date, summary = analysis?.summary,
                discoveredAt = System.currentTimeMillis(), notified = true, baseline = notRelevant, // not relevant: remembered, never announced
            )
            val id = dao.insertItem(item)
            if (id != -1L && !notRelevant) {
                announced++
                val head = analysis?.subject ?: title
                val text = analysis?.summary ?: "নতুন ফাইল পাওয়া গেছে। (AI সারাংশ পাওয়া যায়নি)"
                notify("🔔 ${site.name}: $head", text.take(400), link.url, id.toInt())
            }
        }
        dao.updateSite(site.copy(lastChecked = System.currentTimeMillis()))
        val msg = "✅ $how পড়া হয়েছে · মোট লিংক ${crawl.links.size} · ফাইল/মিল ${candidates.size} · নতুন ${fresh.size}" +
            (if (fresh.isEmpty()) " (নতুন কিছু আসেনি)" else " · জানানো হয়েছে $announced") +
            (if (noSummary > 0) " · ${noSummary}টির AI সারাংশ পাওয়া যায়নি (কী/সীমা/ফাইলের ধরন)" else "") +
            (if (fresh.size > batch.size) " · বাকি ${fresh.size - batch.size}টি পরের চেকে" else "")
        log(site.id, true, msg)
        return CheckSummary(candidates.size, announced, false, null, msg)
    }

    /** Dry run: shows what the watcher would see on this site right now, without saving or announcing anything. */
    suspend fun diagnose(site: WatchSite): String {
        val crawl = crawl(site.url, MAX_PAGES, site.id)
        if (crawl.pages == 0) return "❌ সাইট পড়া যায়নি: ${crawl.error}"
        val keywords = LinkRules.parseKeywords(site.keywords)
        val candidates = LinkRules.candidates(crawl.links, keywords)
        val known = dao.knownUrls(site.id).toSet()
        val fresh = candidates.filter { it.url !in known }
        val sb = StringBuilder()
        sb.append("✅ ${crawl.pages}টি পেজ পড়া গেছে${if (crawl.usedBrowser) " (ব্রাউজারে খুলে)" else ""}\n")
        sb.append("মোট লিংক: ${crawl.links.size}\nফাইল/মিলে যাওয়া লিংক: ${candidates.size}\nআগে থেকে জানা: ${candidates.size - fresh.size} · এখন নতুন: ${fresh.size}\n")
        val sample = (if (fresh.isNotEmpty()) fresh else candidates).take(5)
        if (sample.isNotEmpty()) {
            sb.append(if (fresh.isNotEmpty()) "নতুন লিংকের নমুনা:\n" else "সাইটের ফাইলের নমুনা (সব জানা):\n")
            sample.forEach { sb.append("• ${LinkRules.titleFor(it)}\n  ${it.url}\n") }
        } else {
            sb.append("কোনো ডকুমেন্ট লিংক পাওয়া যায়নি। শব্দ (keyword) দিলে মিল থাকা পেজও ধরা যায়।\n")
        }
        log(site.id, true, "🔎 ডায়াগনস্টিক: ${crawl.pages}টি পেজ · লিংক ${crawl.links.size} · ফাইল/মিল ${candidates.size} · নতুন ${fresh.size}")
        return sb.toString().trim()
    }

    /** Proof that the whole chain works: takes the newest file on the site, reads it with the AI and sends a real notification (nothing is saved). */
    suspend fun testLatest(site: WatchSite): String {
        val crawl = crawl(site.url, 1, site.id)
        if (crawl.pages == 0) return "❌ সাইট পড়া যায়নি: ${crawl.error}"
        val link = LinkRules.candidates(crawl.links, LinkRules.parseKeywords(site.keywords)).firstOrNull { LinkRules.isDocument(it.url) }
            ?: return "এই পেজে পরীক্ষার মতো কোনো ডকুমেন্ট লিংক পাওয়া যায়নি।"
        progress(site.id, "পরীক্ষার ফাইল নামাচ্ছি…")
        val title = LinkRules.titleFor(link)
        val bytes = SiteFetcher.download(link.url) ?: return "❌ ফাইল নামানো যায়নি: $title"
        progress(site.id, "AI দিয়ে ফাইল পড়ছি…")
        val a = analyze(site.goal, title, bytes)
        val head = a?.subject ?: title
        notify("🧪 পরীক্ষা: ${site.name}: $head", (a?.summary ?: "ফাইল নামানো গেছে, কিন্তু AI সারাংশ পাওয়া যায়নি।").take(400), link.url, 900_000 + (site.id % 1000).toInt())
        val line = "🧪 পরীক্ষা সফল: \"$title\" নামানো ও পড়া হয়েছে" + if (a == null) " (AI সারাংশ ছাড়া; কী বা ছবি-সমর্থন দেখুন)" else ""
        log(site.id, a != null, line)
        return line + "\nবিষয়: ${a?.subject ?: "-"} · তারিখ: ${a?.date ?: "-"}\nসারাংশ: ${a?.summary ?: "-"}\nলিংক: ${link.url}\n(একটা নোটিশও পাঠানো হয়েছে)"
    }

    /** One-off search: look at the site now and answer a question from the best matching documents. */
    suspend fun searchOnce(url: String, question: String, maxDocs: Int = 5): String {
        val crawl = crawl(url, 2)
        if (crawl.pages == 0) return "সাইট পড়া যায়নি: ${crawl.error}"
        if (crawl.links.isEmpty()) return "পেজ খোলা গেছে কিন্তু কোনো লিংক পাওয়া যায়নি।"
        val ranked = LinkRules.rank(crawl.links, LinkRules.keywordsFromQuestion(question)).take(maxDocs)
        if (ranked.isEmpty()) return "সাইটে ${crawl.links.size}টি লিংক আছে, কিন্তু কোনো ডকুমেন্ট বা মিলে যাওয়া লিংক পাইনি।"
        val sb = StringBuilder("সাইটে ${crawl.links.size}টি লিংক পাওয়া গেছে; সবচেয়ে মিলে যাওয়া ${ranked.size}টি:\n")
        ranked.forEachIndexed { i, link ->
            val title = LinkRules.titleFor(link)
            sb.append("${i + 1}. $title\nলিংক: ${link.url}\n")
            val bytes = if (LinkRules.isDocument(link.url)) SiteFetcher.download(link.url) else null
            val a = bytes?.let { analyze(question, title, it) }
            if (a != null) sb.append("বিষয়: ${a.subject ?: "-"} · তারিখ: ${a.date ?: "-"}\nসারাংশ: ${a.summary ?: "-"}\n")
        }
        return sb.toString()
    }

    companion object {
        const val MAX_PAGES = 5
        const val MAX_NEW_PER_RUN = 5
    }
}
