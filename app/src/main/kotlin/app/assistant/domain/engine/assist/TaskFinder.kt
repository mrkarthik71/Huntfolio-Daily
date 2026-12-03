package app.assistant.domain.engine.assist

import app.assistant.domain.engine.ask.AskParser
import java.time.LocalDate
import java.util.Locale

/** When a found task should be done; the User can change it before adding. */
enum class FoundWhen { TODAY, TOMORROW, THIS_WEEK, NONE }

/** One to-do found in a piece of text. [on] is set when the text named a day. */
data class FoundTask(val title: String, val whenHint: FoundWhen, val on: LocalDate?)

/**
 * Finds to-dos in text the User pastes or shares (a message, meeting notes, a note), with rules:
 * checklist lines, lines that start with an action verb, "need to / have to / remember to / don't
 * forget to …" phrases, and "please …" requests. A day phrase ("tomorrow", "by Friday") becomes the
 * planned day. Nothing is added until the User ticks what to keep.
 */
object TaskFinder {
    const val MAX_TASKS = 12
    private const val MIN_TITLE = 3
    private const val MAX_TITLE = 120
    private val opt = setOf(RegexOption.IGNORE_CASE)

    private val VERBS = setOf(
        "call", "email", "mail", "message", "text", "whatsapp", "reply", "send", "submit", "pay", "book", "buy", "order", "get",
        "pick", "drop", "collect", "renew", "file", "fill", "sign", "print", "scan", "upload", "download", "share", "review",
        "check", "confirm", "update", "fix", "finish", "complete", "prepare", "write", "draft", "plan", "schedule", "meet",
        "visit", "clean", "cancel", "return", "transfer", "apply", "register", "follow", "remind", "ask", "tell", "inform",
        "arrange", "organise", "organize", "set", "start", "learn", "read", "watch", "practice", "practise", "test", "deliver",
    )
    private val bullet = Regex("^\\s*(?:[-*•▪◦]|\\d{1,2}[.)]|\\[\\s?[xX]?\\s?]|☐|✅|✔)\\s*")
    private val phrase =
        Regex("\\b(?:i |we )?(?:need to|have to|has to|must|should|remember to|don'?t forget to|do not forget to|todo:?|to-do:?|action:?)\\s+(.+)", opt)
    private val please = Regex("\\b(?:please|pls|kindly|can you|could you)\\s+(.+)", opt)
    private val dayPhrase = Regex(
        "\\s*,?\\s*\\b(?:by |on |before |this )?(today|tonight|tomorrow|tmrw|next week|this week|in \\d{1,2} days?|" +
            "monday|tuesday|wednesday|thursday|friday|saturday|sunday|mon|tue|wed|thu|fri|sat|sun|eod|end of (?:the )?day)\\b\\.?",
        opt,
    )
    private val sentenceSplit = Regex("(?<=[.!?;])\\s+|\\n+")

    fun find(text: String, today: LocalDate): List<FoundTask> {
        val out = LinkedHashMap<String, FoundTask>()
        for (raw in sentenceSplit.split(text)) {
            if (out.size >= MAX_TASKS) break
            lineTask(raw.trim(), today)?.let { t -> out.putIfAbsent(t.title.lowercase(Locale.ROOT), t) }
        }
        return out.values.toList()
    }

    /** The to-do in one line or sentence, or null when it holds none. */
    private fun lineTask(line: String, today: LocalDate): FoundTask? {
        if (line.isEmpty()) return null
        val isBullet = bullet.containsMatchIn(line)
        val body = bullet.replace(line, "").trim()
        val candidate = phrase.find(body)?.groupValues?.get(1)
            ?: please.find(body)?.groupValues?.get(1)
            ?: body.takeIf { isBullet || startsWithVerb(it) }
        return candidate?.takeIf { isBullet || !it.trim().endsWith("?") }?.let { toTask(it, today) }
    }

    private fun startsWithVerb(s: String): Boolean = s.lowercase(Locale.ROOT).split(Regex("\\s+")).firstOrNull()?.trim(',', ':') in VERBS

    private fun toTask(raw: String, today: LocalDate): FoundTask? {
        val dayMatch = dayPhrase.findAll(raw).lastOrNull()
        val phraseText = dayMatch?.groupValues?.get(1)?.lowercase(Locale.ROOT)
        val title = (if (dayMatch != null) raw.removeRange(dayMatch.range) else raw)
            .trim().trimEnd('.', ',', ';', '!', ':').replace(Regex("\\s+"), " ")
            .replaceFirstChar { it.titlecase(Locale.ROOT) }
        if (title.length < MIN_TITLE) return null
        val (hint, day) = when (phraseText) {
            null -> FoundWhen.NONE to null
            "today", "tonight", "eod", "end of day", "end of the day" -> FoundWhen.TODAY to today
            "tomorrow", "tmrw" -> FoundWhen.TOMORROW to today.plusDays(1)
            "this week" -> FoundWhen.THIS_WEEK to null
            else -> (AskParser.dayFrom(phraseText, today)?.let { FoundWhen.THIS_WEEK to it }) ?: (FoundWhen.NONE to null)
        }
        return FoundTask(title.take(MAX_TITLE), hint, day)
    }
}
