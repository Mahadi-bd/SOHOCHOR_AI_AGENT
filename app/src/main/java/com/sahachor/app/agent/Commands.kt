package com.sahachor.app.agent

/** Slash commands: reusable prompt "skills". The chat shows what the user typed; the model receives the expanded instruction. */
object CommandLibrary {
    data class Cmd(val name: String, val help: String, val instruction: String)

    private const val FILE = "Put the complete content in a file with create_document (pdf unless the user asked for another format), then reply with a short summary."

    val all = listOf(
        Cmd("brainstorm", "বিষয় নিয়ে আইডিয়ার তালিকা", "Brainstorm 10 distinct, concrete ideas on the topic, grouped by theme, each with one line on why it could work."),
        Cmd("ideate", "একটি আইডিয়া গভীরে নেওয়া", "Take the idea and develop it: target user, core value, first 3 steps to test it cheaply, main risks."),
        Cmd("repurpose", "এক কনটেন্ট থেকে একাধিক ফরম্যাট", "Repurpose the content into: a short social post, a longer post, a 30-second script, and 3 key takeaways."),
        Cmd("viral", "সোশ্যাল মিডিয়া হুক ও পরিকল্পনা", "Create 5 scroll-stopping hooks and a simple 7-day posting plan for the topic. Be honest that virality cannot be guaranteed."),
        Cmd("businessplan", "ব্যবসা পরিকল্পনা (ফাইল)", "Write a practical business plan: summary, problem, solution, market, customers, revenue model, costs, marketing, risks, 90-day plan. Mark every assumption clearly. Include a short Legal considerations section (general information, not legal advice). $FILE"),
        Cmd("competitor", "প্রতিযোগী বিশ্লেষণ", "Analyse competitors. If the user gave links, read them with fetch_url. Never invent facts: label anything unverified as an assumption. Compare features, pricing, strengths, weaknesses and gaps. $FILE"),
        Cmd("positioning", "বাজারে অবস্থান ও বার্তা", "Define positioning: target customer, category, key difference, proof points, one-line statement, and 3 message variants."),
        Cmd("proposal", "ক্লায়েন্ট প্রস্তাব (ফাইল)", "Write a client proposal: understanding of the need, approach, deliverables, timeline, pricing placeholders, terms to confirm. Do not invent prices or facts. Include a short Legal considerations note (general information, not legal advice). $FILE"),
        Cmd("presentation", "প্রেজেন্টেশন স্লাইড (ফাইল)", "Create a presentation with create_document format pptx: 6-10 slides, each with a clear title and 3-5 short bullet points (max about 12 words each), a fitting theme, then reply with a 2-line summary."),
        Cmd("legal", "আইনি ঝুঁকি যাচাই", "The user describes a plan or activity. Assume Bangladesh unless the user names another country. Identify the likely legal areas (for example business registration and trade licence, tax and VAT, copyright and trademarks, data protection and privacy, consumer protection, contracts and employment, app-store or platform policies, sector rules). For each: what to check, a risk level (low, medium, high) and a concrete next step. State clearly that this is general information, not legal advice, that laws change, and that a licensed lawyer should confirm anything important. Never invent law names or section numbers; say when unsure. If the user gave official links, read them with fetch_url."),
        Cmd("hisab", "মাসিক হিসাবের রিপোর্ট (ফাইল)", "Call finance_summary for the month or period the user names (default this month). Then create a clear income and expense report with create_document: formats pdf and xlsx, a short summary section (income, expense, balance), a table of expense by category with the share of the total, and a table of the entries. Use only the numbers returned by finance_summary and never invent any. If there are no entries, say so instead of making a file."),
        Cmd("summary", "সারাংশ (ফাইল, লিংক বা চ্যাট)", "Summarise what the user attached (file text or images/PDF pages), or the web page link they gave (use fetch_url), or if neither exists the conversation so far. Give: a one-line gist, 5 to 8 key points, important numbers, dates and names exactly as written, decisions or deadlines, and next actions if any. Never add facts that are not in the source. If something is unreadable, say what could not be read. Reply in the user's language."),
        Cmd("notice", "নোটিশ/বিজ্ঞপ্তি (ফাইল)", "Write a Bengali office notice (নোটিশ বা বিজ্ঞপ্তি) with these sections in order: প্রতিষ্ঠানের নাম, স্মারক নং, তারিখ, বিষয়, মূল বক্তব্য (clear and short), কার্যকর হওয়ার তারিখ ও সময় (only if given), কর্তৃপক্ষের নাম ও পদবি (signature). Never invent a fact: if the user did not give a date, number, place or name, leave a placeholder such as [তারিখ লিখুন] or ask first. One Bengali style only. Lay it out professionally with the section fields: align right for the date, style subject for the বিষয় line, align justify for body paragraphs, style signature for the name and designation at the end. Create docx and pdf together with create_document (formats), then reply with a short summary."),
        Cmd("application", "আবেদন (ফাইল)", "Write a Bengali application (আবেদন) with these sections in order: তারিখ, প্রাপকের পদবি ও প্রতিষ্ঠান, বিষয়, সম্বোধন (জনাব/মহোদয়), ভূমিকা, মূল অনুরোধ ও কারণ, সমাপনী (বিনীত নিবেদন), আবেদনকারীর নাম ও পরিচয়. Never invent a fact; use placeholders such as [নাম লিখুন] for anything the user did not give. One Bengali style only. Lay it out professionally with the section fields: align right for the date, style subject for the বিষয় line, align justify for body paragraphs, style signature for the name and designation at the end. Create docx and pdf together with create_document (formats), then reply with a short summary."),
        Cmd("letter", "অফিসিয়াল চিঠি (ফাইল)", "Write a formal Bengali official letter with these sections in order: স্মারক নং, তারিখ, প্রাপক, বিষয়, সূত্র (only if given), সম্বোধন, মূল অংশ, উপসংহার ও ধন্যবাদ, স্বাক্ষর ও পদবি, অনুলিপি (only if given). Never invent a fact; use placeholders for anything the user did not give. One Bengali style only. Lay it out professionally with the section fields: align right for the date, style subject for the বিষয় line, align justify for body paragraphs, style signature for the name and designation at the end. Create docx and pdf together with create_document (formats), then reply with a short summary."),
        Cmd("order", "অফিস আদেশ (ফাইল)", "Write a Bengali office order (অফিস আদেশ) with these sections in order: স্মারক নং, তারিখ, বিষয়, আদেশের বিবরণ (numbered points), কার্যকর হওয়ার তারিখ, কর্তৃপক্ষের আদেশক্রমে ও স্বাক্ষর, বিতরণ বা অনুলিপি. Never invent a fact; use placeholders for anything the user did not give. One Bengali style only. Lay it out professionally with the section fields: align right for the date, style subject for the বিষয় line, align justify for body paragraphs, style signature for the name and designation at the end. Create docx and pdf together with create_document (formats), then reply with a short summary."),
        Cmd("meeting", "মিটিংয়ের প্রস্তুতি (ফাইল)", "Prepare a meeting pack: objective, agenda with timings, key talking points, likely questions with answers, decisions needed, follow-up checklist. $FILE"),
    )

    fun helpText(): String = "উপলব্ধ কমান্ড:\n" + all.joinToString("\n") { "/${it.name} <বিষয়> — ${it.help}" }

    /** Returns the expanded prompt, or null when the text is not a known command. */
    fun expand(text: String): String? {
        val t = text.trim()
        if (!t.startsWith("/")) return null
        val name = t.substring(1).substringBefore(' ').lowercase()
        val c = all.firstOrNull { it.name == name } ?: return null
        val arg = t.substringAfter(' ', "").trim().ifEmpty { "(none given: ask the user what the topic is before doing anything else)" }
        return "${c.instruction}\n\nUser input: $arg"
    }
}
