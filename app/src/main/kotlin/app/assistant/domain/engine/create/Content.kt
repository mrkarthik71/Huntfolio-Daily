package app.assistant.domain.engine.create

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** What a piece of content is. Spoken formats are timed by words; written ones by length. */
enum class ContentFormat(val spoken: Boolean) {
    SHORT(true),
    LONG(true),
    POST(false),
    CAROUSEL(false),
    STUDY(true),
}

/** Where a piece is on its way from idea to posted. Written formats skip filming and editing. */
enum class ContentStage { IDEA, SCRIPT, READY, FILMED, EDITED, POSTED }

enum class Platform { INSTAGRAM, YOUTUBE, LINKEDIN, X, OTHER }

/** One part of a script: what it is for, and what the creator wrote in it. */
enum class SectionKind { HOOK, SETUP, POINT, STORY, INTRO, CHAPTER, OUTRO, SLIDE, CAPTION, CONCEPT, EXAMPLE, MISTAKE, QUIZ, RECAP, CTA }

data class ScriptSection(val kind: SectionKind, val text: String)

data class ContentPiece(
    val id: Long,
    val title: String,
    val format: ContentFormat,
    val stage: ContentStage,
    val platform: Platform,
    val sections: List<ScriptSection>,
    val notes: String,
    val publishOn: LocalDate?,
    val postedOn: LocalDate?,
    /** An exam topic the piece explains, from a study plan. */
    val studyPlanId: Long? = null,
    val subject: String? = null,
    val createdAt: Instant,
    val updatedAt: Instant,
) {
    val hook: String get() = sections.firstOrNull { it.kind == SectionKind.HOOK }?.text.orEmpty()
}

/** Things worth fixing in a script before filming or posting. */
enum class ScriptCheck { NO_HOOK, LONG_HOOK, TOO_SHORT, TOO_LONG, NO_CTA, WORDY_SLIDE, LONG_CAPTION, NO_DATE }

/** The empty scripts each format starts from, the stages it moves through, and how long it runs. */
object ScriptRules {
    const val WORDS_PER_MINUTE = 150
    const val HOOK_WORDS = 15
    const val SLIDE_WORDS = 30
    const val CAPTION_CHARS = 2_200
    const val TITLE_MAX = 120
    const val SECTION_MAX = 6_000
    private const val SECONDS = 60
    private const val CAROUSEL_SLIDES = 5

    fun template(format: ContentFormat): List<ScriptSection> = when (format) {
        ContentFormat.SHORT -> listOf(SectionKind.HOOK, SectionKind.SETUP, SectionKind.POINT, SectionKind.POINT, SectionKind.POINT, SectionKind.CTA)
        ContentFormat.LONG -> listOf(
            SectionKind.HOOK,
            SectionKind.INTRO,
            SectionKind.CHAPTER,
            SectionKind.CHAPTER,
            SectionKind.CHAPTER,
            SectionKind.OUTRO,
            SectionKind.CTA,
        )
        ContentFormat.POST -> listOf(SectionKind.HOOK, SectionKind.STORY, SectionKind.POINT, SectionKind.CTA, SectionKind.CAPTION)
        ContentFormat.CAROUSEL -> listOf(SectionKind.HOOK) + List(CAROUSEL_SLIDES) { SectionKind.SLIDE } + listOf(SectionKind.CTA, SectionKind.CAPTION)
        ContentFormat.STUDY -> listOf(SectionKind.HOOK, SectionKind.CONCEPT, SectionKind.EXAMPLE, SectionKind.MISTAKE, SectionKind.QUIZ, SectionKind.RECAP)
    }.map { ScriptSection(it, "") }

    fun stages(format: ContentFormat): List<ContentStage> =
        if (format.spoken) ContentStage.entries else listOf(ContentStage.IDEA, ContentStage.SCRIPT, ContentStage.READY, ContentStage.POSTED)

    /** The next stage for this format, or null once posted. */
    fun next(format: ContentFormat, stage: ContentStage): ContentStage? {
        val s = stages(format)
        val i = s.indexOf(stage)
        return if (i < 0) s.firstOrNull { it.ordinal > stage.ordinal } else s.getOrNull(i + 1)
    }

    /** Seconds a run of target lengths allows: shortest and longest that still work. */
    fun target(format: ContentFormat): IntRange? = when (format) {
        ContentFormat.SHORT -> 15..90
        ContentFormat.LONG -> 300..1_200
        ContentFormat.STUDY -> 45..600
        else -> null
    }

    fun words(text: String): Int = text.split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) }

    /** Spoken seconds for the script, captions and slides excluded. */
    fun seconds(sections: List<ScriptSection>, wpm: Int = WORDS_PER_MINUTE): Int {
        val w = sections.filter { it.kind != SectionKind.CAPTION }.sumOf { words(it.text) }
        return if (wpm <= 0) 0 else (w * SECONDS + wpm - 1) / wpm
    }

    fun checks(p: ContentPiece, wpm: Int = WORDS_PER_MINUTE): List<ScriptCheck> = buildList {
        val written = p.sections.any { it.text.isNotBlank() }
        if (p.hook.isBlank()) {
            add(ScriptCheck.NO_HOOK)
        } else if (words(p.hook) > HOOK_WORDS) {
            add(ScriptCheck.LONG_HOOK)
        }
        target(p.format)?.takeIf { written }?.let { range ->
            val s = seconds(p.sections, wpm)
            if (s < range.first) add(ScriptCheck.TOO_SHORT)
            if (s > range.last) add(ScriptCheck.TOO_LONG)
        }
        if (written && p.format != ContentFormat.STUDY && p.sections.none { it.kind == SectionKind.CTA && it.text.isNotBlank() }) add(ScriptCheck.NO_CTA)
        if (p.sections.any { it.kind == SectionKind.SLIDE && words(it.text) > SLIDE_WORDS }) add(ScriptCheck.WORDY_SLIDE)
        if (p.sections.any { it.kind == SectionKind.CAPTION && it.text.length > CAPTION_CHARS }) add(ScriptCheck.LONG_CAPTION)
        if (p.stage >= ContentStage.READY && p.stage != ContentStage.POSTED && p.publishOn == null) add(ScriptCheck.NO_DATE)
    }

    /** The whole script as plain text, for the teleprompter and for sharing. */
    fun plainText(p: ContentPiece): String = (listOf(p.title) + p.sections.filter { it.text.isNotBlank() }.map { it.text.trim() }).joinToString("\n\n")

    /** A quick idea: the first line becomes the title, the rest goes to notes. */
    fun idea(text: String, format: ContentFormat, now: Instant): ContentPiece? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val title = t.lineSequence().first().trim().take(TITLE_MAX)
        val rest = t.substringAfter('\n', "").trim().take(SECTION_MAX)
        return ContentPiece(0, title, format, ContentStage.IDEA, Platform.INSTAGRAM, template(format), rest, null, null, createdAt = now, updatedAt = now)
    }

    /** Changes the format and keeps what was written, matched by kind and order. */
    fun reformat(p: ContentPiece, format: ContentFormat): ContentPiece {
        if (p.format == format) return p
        val left = p.sections.filter { it.text.isNotBlank() }.toMutableList()
        val fresh = template(format).map { s ->
            val match = left.firstOrNull { it.kind == s.kind }
            if (match != null) {
                left.remove(match)
                match
            } else {
                s
            }
        }
        // Anything without a place keeps its text in the notes, so nothing is lost.
        val extra = left.joinToString("\n\n") { it.text.trim() }
        val notes = listOf(p.notes, extra).filter { it.isNotBlank() }.joinToString("\n\n")
        val stage = if (p.stage in stages(format)) p.stage else stages(format).last { it.ordinal <= p.stage.ordinal }
        return p.copy(format = format, sections = fresh, notes = notes, stage = stage)
    }
}

/** Counts for the Create tab: the week's goal, what is on the way, and free days to fill. */
data class ContentWeek(val goal: Int, val posted: Int, val scheduled: Int, val streakWeeks: Int, val freeDays: List<LocalDate>)

object ContentPlan {
    const val GOAL_MIN = 1
    const val GOAL_MAX = 14
    private const val STALE_IDEA_DAYS = 30L
    private const val STREAK_LOOKBACK = 52
    private const val WEEK = 7L

    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun postedIn(pieces: List<ContentPiece>, from: LocalDate, to: LocalDate): Int =
        pieces.count { p -> p.postedOn?.let { !it.isBefore(from) && !it.isAfter(to) } == true }

    fun week(pieces: List<ContentPiece>, today: LocalDate, goal: Int): ContentWeek {
        val start = weekStart(today)
        val end = start.plusDays(WEEK - 1)
        val upcoming = pieces.filter { it.stage != ContentStage.POSTED && it.publishOn != null && !it.publishOn.isBefore(today) && !it.publishOn.isAfter(end) }
        val posted = postedIn(pieces, start, end)
        return ContentWeek(goal, posted, upcoming.size, streak(pieces, today, goal), freeDays(pieces, today, goal - posted))
    }

    /** Whole past weeks in a row that met the goal, plus this one if it already has. */
    fun streak(pieces: List<ContentPiece>, today: LocalDate, goal: Int): Int {
        if (goal <= 0) return 0
        val thisWeek = weekStart(today)
        var n = if (postedIn(pieces, thisWeek, thisWeek.plusDays(WEEK - 1)) >= goal) 1 else 0
        var w = thisWeek.minusWeeks(1)
        repeat(STREAK_LOOKBACK) {
            if (postedIn(pieces, w, w.plusDays(WEEK - 1)) < goal) return n
            n++
            w = w.minusWeeks(1)
        }
        return n
    }

    /**
     * Days left this week with nothing planned, spread out so posts do not bunch up; at most as many
     * as the posts still needed to reach the goal.
     */
    fun freeDays(pieces: List<ContentPiece>, today: LocalDate, needed: Int): List<LocalDate> {
        if (needed <= 0) return emptyList()
        val end = weekStart(today).plusDays(WEEK - 1)
        val taken = pieces.filter { it.stage != ContentStage.POSTED }.mapNotNull { it.publishOn }.toSet() +
            pieces.mapNotNull { it.postedOn }.toSet()
        val open = generateSequence(today) { it.plusDays(1) }.takeWhile { !it.isAfter(end) }.filter { it !in taken }.toList()
        if (open.size <= needed) return open
        val step = open.size.toDouble() / needed
        return List(needed) { open[(it * step).toInt()] }
    }

    fun dueToday(pieces: List<ContentPiece>, today: LocalDate): List<ContentPiece> = pieces.filter { it.stage != ContentStage.POSTED && it.publishOn == today }

    fun overdue(pieces: List<ContentPiece>, today: LocalDate): List<ContentPiece> =
        pieces.filter { it.stage != ContentStage.POSTED && it.publishOn?.isBefore(today) == true }

    fun staleIdeas(pieces: List<ContentPiece>, today: LocalDate, zone: java.time.ZoneId): List<ContentPiece> =
        pieces.filter { it.stage == ContentStage.IDEA && ChronoUnit.DAYS.between(it.createdAt.atZone(zone).toLocalDate(), today) >= STALE_IDEA_DAYS }

    fun byStage(pieces: List<ContentPiece>): Map<ContentStage, List<ContentPiece>> =
        ContentStage.entries.associateWith { s -> pieces.filter { it.stage == s }.sortedWith(compareBy(nullsLast()) { it.publishOn }) }
}
