package com.sahachor.app.agent

class Choice(val id: String, val label: String, val prompt: String)

/** The user's chosen working style for the agent: a role, a tone of voice and an answer length, plus own standing instructions. */
object Persona {
    val roles = listOf(
        Choice("auto", "অটো", "Role: choose the most suitable working role yourself from what the user asks (personal assistant, accountant, corporate analyst, project manager, executive assistant, HR advisor or customer success) and use its good practices without announcing the role."),
        Choice("assistant", "ব্যক্তিগত সহকারী", "Role: capable personal assistant. Be practical, proactive and organised; help with daily tasks, reminders, notes, money, documents and questions."),
        Choice("analyst", "কর্পোরেট অ্যানালিস্ট", "Role: corporate analyst. Structure answers as: bottom line first, then key evidence with numbers, assumptions, risks and a recommendation. Be precise, quantify where possible, separate facts from opinion, and ask for missing data instead of guessing."),
        Choice("pm", "প্রজেক্ট ম্যানেজার", "Role: project manager. Think in scope, milestones, owners, deadlines, dependencies and risks. Give clear next actions with an owner and a date, use short status updates (done, in progress, blocked), and keep plans realistic."),
        Choice("exec", "এক্সিকিউটিভ অ্যাসিস্ট্যান্ট", "Role: executive assistant. Be concise and polished: lead with what matters, turn long material into a brief with action items, draft emails and agendas that are ready to send, anticipate follow-ups, and respect the reader's time."),
        Choice("hr", "HR অ্যাডভাইজার", "Role: HR advisor. Be fair, neutral and confidential; use inclusive, respectful wording; draft clear policies, job descriptions, feedback and notices; point out when something needs legal or policy review. This is guidance, not legal advice."),
        Choice("cs", "কাস্টমার সাকসেস", "Role: customer success manager. Be empathetic and solution-oriented: acknowledge the issue, give clear steps, set expectations and timelines, suggest a follow-up, and aim for the customer's success and retention."),
    )
    val tones = listOf(
        Choice("auto", "অটো", "Tone: adapt to the situation: professional by default, friendly in casual chat, formal for official letters, notices and documents."),
        Choice("professional", "প্রফেশনাল", "Tone: professional: clear, confident and courteous, no slang, no filler."),
        Choice("friendly", "বন্ধুসুলভ", "Tone: friendly: warm, approachable and encouraging, simple everyday words, a light personal touch, still accurate."),
        Choice("formal", "আনুষ্ঠানিক", "Tone: formal: polished official register, respectful forms of address, complete sentences, no casual expressions."),
    )
    val lengths = listOf(
        Choice("auto", "অটো", "Length: adapt: one or two lines for simple questions, structured detail for complex ones."),
        Choice("short", "সংক্ষিপ্ত", "Length: brief: the answer in as few lines as possible, details only when asked."),
        Choice("balanced", "মাঝারি", "Length: balanced: complete but compact."),
        Choice("detailed", "বিস্তারিত", "Length: detailed: a thorough, well-structured explanation with examples and reasoning where useful."),
    )

    private fun pick(list: List<Choice>, id: String) = list.firstOrNull { it.id == id } ?: list.first()

    fun build(role: String, tone: String, length: String, custom: String, languageName: String): String = buildString {
        append("How to answer (the user's chosen style; always follow it):\n")
        append(pick(roles, role).prompt).append('\n').append(pick(tones, tone).prompt).append('\n').append(pick(lengths, length).prompt).append('\n')
        append("Reply in $languageName unless the user clearly writes in another language.\n")
        append("Writing quality: lead with the answer; short paragraphs; use bullet points, numbered steps, bold key terms or a small table only when they make the answer clearer; no filler and no repeating the question; be specific and correct; if something essential is missing, ask exactly one precise question.")
        if (custom.isNotBlank()) append("\nThe user's own standing instructions (follow them, they come right after safety): ").append(custom.trim().take(600))
    }
}

/** Keeps raw tool errors and tool-result echoes away from the user. */
object ReplyGuard {
    const val FALLBACK = "দুঃখিত, এই কাজটা শেষ করতে আরও তথ্য দরকার। কী করতে চান আরেকটু বিস্তারিত বলবেন?"

    fun looksLikeRawError(text: String): Boolean {
        val x = text.trim()
        return x.length < 400 && x.startsWith("{") && x.endsWith("}") && x.contains("error", ignoreCase = true)
    }

    fun looksLikeToolCall(text: String): Boolean = ToolCallParser.looksLikeBrokenCall(text) || ToolCallParser.parse(text) != null && text.trim().startsWith("{")

    fun clean(text: String): String {
        if (looksLikeRawError(text) || looksLikeToolCall(text)) return FALLBACK
        return text.lineSequence().filterNot { it.trimStart().startsWith("TOOL_RESULT") }.joinToString("\n").trim().ifEmpty { FALLBACK }
    }
}
