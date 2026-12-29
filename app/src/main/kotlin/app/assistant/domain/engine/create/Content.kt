package app.assistant.domain.engine.create

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Where the piece goes out. Spoken formats are timed by words; written ones are not. */
enum class ContentFormat(val spoken: Boolean) {
    REEL(true),
    YOUTUBE(true),
    POST(false),
    CAROUSEL(false),
    EXAM(true),
}

/** Where a piece is on its way from idea to posted. Written formats skip filming and editing. */
enum class ContentStage { IDEA, SCRIPT, READY, FILMED, EDITED, POSTED }

enum class Platform { INSTAGRAM, YOUTUBE, LINKEDIN, X, OTHER }

/** One part of a script. Each has its own guiding question in the editor. */
enum class SectionKind {
    TOPIC,
    HOOK,
    CLAIM,
    COVER,
    QUESTION,
    ANSWER,
    BIG_QUESTION,
    SOLUTION,
    PROBLEM,
    CAUSE,
    PROOF,
    MYTH,
    BELIEF,
    FACT,
    INSTEAD,
    MISTAKE,
    BEFORE,
    TURN,
    AFTER,
    LESSON,
    PROMISE,
    STEP,
    REASON,
    EXAMPLE,
    COUNTER,
    STANCE,
    CONCEPT,
    QUIZ,
    RECAP,
    CHAPTER,
    SLIDE,
    SUMMARY,
    CAPTION,
    CTA,
    ;

    /** The parts that open a piece and have to stop the scroll. */
    val opens: Boolean get() = this == HOOK || this == CLAIM || this == COVER

    /** Parts that are written down but not said on camera. */
    val spoken: Boolean get() = this != TOPIC && this != CAPTION
}

/**
 * A way to think a piece through, part by part. The creator picks one; the parts appear in order,
 * each asking the question that part should answer. [more] is the part that can be repeated.
 */
enum class Framework(val format: ContentFormat, val parts: List<SectionKind>, val more: SectionKind? = null) {
    QUESTION_LADDER(
        ContentFormat.REEL,
        listOf(SectionKind.TOPIC, SectionKind.HOOK, SectionKind.QUESTION, SectionKind.ANSWER, SectionKind.BIG_QUESTION, SectionKind.SOLUTION, SectionKind.CTA),
    ),
    PROBLEM_SOLUTION(
        ContentFormat.REEL,
        listOf(SectionKind.HOOK, SectionKind.PROBLEM, SectionKind.CAUSE, SectionKind.SOLUTION, SectionKind.PROOF, SectionKind.CTA),
    ),
    MYTH_FACT(ContentFormat.REEL, listOf(SectionKind.HOOK, SectionKind.MYTH, SectionKind.BELIEF, SectionKind.FACT, SectionKind.INSTEAD, SectionKind.CTA)),
    MISTAKES(
        ContentFormat.REEL,
        listOf(SectionKind.HOOK, SectionKind.MISTAKE, SectionKind.MISTAKE, SectionKind.MISTAKE, SectionKind.CTA),
        SectionKind.MISTAKE,
    ),
    STORY(ContentFormat.REEL, listOf(SectionKind.HOOK, SectionKind.BEFORE, SectionKind.TURN, SectionKind.AFTER, SectionKind.LESSON, SectionKind.CTA)),
    HOW_TO(
        ContentFormat.REEL,
        listOf(SectionKind.HOOK, SectionKind.PROMISE, SectionKind.STEP, SectionKind.STEP, SectionKind.STEP, SectionKind.CTA),
        SectionKind.STEP,
    ),
    HOT_TAKE(ContentFormat.POST, listOf(SectionKind.CLAIM, SectionKind.REASON, SectionKind.EXAMPLE, SectionKind.COUNTER, SectionKind.STANCE, SectionKind.CTA)),
    EXAM_EXPLAINER(
        ContentFormat.EXAM,
        listOf(SectionKind.HOOK, SectionKind.CONCEPT, SectionKind.EXAMPLE, SectionKind.MISTAKE, SectionKind.QUIZ, SectionKind.RECAP),
        SectionKind.EXAMPLE,
    ),
    YOUTUBE_LONG(
        ContentFormat.YOUTUBE,
        listOf(SectionKind.HOOK, SectionKind.PROMISE, SectionKind.CHAPTER, SectionKind.CHAPTER, SectionKind.CHAPTER, SectionKind.RECAP, SectionKind.CTA),
        SectionKind.CHAPTER,
    ),
    CAROUSEL(
        ContentFormat.CAROUSEL,
        listOf(
            SectionKind.COVER,
            SectionKind.SLIDE,
            SectionKind.SLIDE,
            SectionKind.SLIDE,
            SectionKind.SLIDE,
            SectionKind.SUMMARY,
            SectionKind.CTA,
            SectionKind.CAPTION,
        ),
        SectionKind.SLIDE,
    ),
}

data class ScriptSection(val kind: SectionKind, val text: String)

data class ContentPiece(
    val id: Long,
    val title: String,
    val format: ContentFormat,
    val stage: ContentStage,
    val platform: Platform,
    /** Null until the creator picks one; an idea has no script yet. */
    val framework: Framework?,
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
    val hook: String get() = sections.firstOrNull { it.kind.opens }?.text.orEmpty()

    val written: Boolean get() = sections.any { it.text.isNotBlank() }
}

/** Things worth fixing before filming or posting, most important first. */
enum class ScriptCheck { NO_HOOK, LONG_HOOK, TOO_LONG, TOO_SHORT, NO_CTA, WORDY_SLIDE, LONG_CAPTION, NO_DATE }

object ScriptRules {
    const val WORDS_PER_MINUTE = 150
    const val HOOK_WORDS = 15
    const val SLIDE_WORDS = 30
    const val CAPTION_CHARS = 2_200
    const val TITLE_MAX = 120
    const val SECTION_MAX = 6_000
    private const val SECONDS = 60

    fun template(f: Framework): List<ScriptSection> = f.parts.map { ScriptSection(it, "") }

    fun stages(format: ContentFormat): List<ContentStage> =
        if (format.spoken) ContentStage.entries else listOf(ContentStage.IDEA, ContentStage.SCRIPT, ContentStage.READY, ContentStage.POSTED)

    /** The next stage for this format, or null once posted. */
    fun next(format: ContentFormat, stage: ContentStage): ContentStage? {
        val s = stages(format)
        val i = s.indexOf(stage)
        return if (i < 0) s.firstOrNull { it.ordinal > stage.ordinal } else s.getOrNull(i + 1)
    }

    /** Shortest and longest run, in seconds, that still works for the format. */
    fun target(format: ContentFormat): IntRange? = when (format) {
        ContentFormat.REEL -> 15..90
        ContentFormat.YOUTUBE -> 300..1_200
        ContentFormat.EXAM -> 45..600
        else -> null
    }

    fun words(text: String): Int = text.split(Regex("\\s+")).count { it.any(Char::isLetterOrDigit) }

    /** Spoken seconds: topic notes and captions are not said, so they do not count. */
    fun seconds(sections: List<ScriptSection>, wpm: Int = WORDS_PER_MINUTE): Int {
        val w = sections.filter { it.kind.spoken }.sumOf { words(it.text) }
        return if (wpm <= 0) 0 else (w * SECONDS + wpm - 1) / wpm
    }

    fun checks(p: ContentPiece, wpm: Int = WORDS_PER_MINUTE): List<ScriptCheck> = buildList {
        if (p.framework == null) return@buildList
        val hookWords = words(p.hook)
        if (hookWords == 0) {
            add(ScriptCheck.NO_HOOK)
        } else if (hookWords > HOOK_WORDS) {
            add(ScriptCheck.LONG_HOOK)
        }
        if (p.format.spoken && p.written) {
            target(p.format)?.let { range ->
                val s = seconds(p.sections, wpm)
                if (s > range.last) add(ScriptCheck.TOO_LONG)
                if (s < range.first && p.stage >= ContentStage.READY) add(ScriptCheck.TOO_SHORT)
            }
        }
        if (missingCta(p)) add(ScriptCheck.NO_CTA)
        if (p.sections.any { it.kind == SectionKind.SLIDE && words(it.text) > SLIDE_WORDS }) add(ScriptCheck.WORDY_SLIDE)
        if (p.sections.any { it.kind == SectionKind.CAPTION && it.text.length > CAPTION_CHARS }) add(ScriptCheck.LONG_CAPTION)
        if (p.stage >= ContentStage.READY && p.stage != ContentStage.POSTED && p.publishOn == null) add(ScriptCheck.NO_DATE)
    }

    /** Only once the rest is written: a missing ending is not news while the middle is still empty. */
    private fun missingCta(p: ContentPiece): Boolean {
        val cta = p.sections.filter { it.kind == SectionKind.CTA }
        if (cta.isEmpty() || cta.any { it.text.isNotBlank() }) return false
        return p.stage >= ContentStage.READY || p.sections.filter { it.kind != SectionKind.CTA }.all { it.text.isNotBlank() }
    }

    /** The spoken script as plain text, for the teleprompter and for sharing. */
    fun plainText(p: ContentPiece): String = (
        listOf(p.title) + p.sections.filter { it.kind.spoken && it.text.isNotBlank() }.map { it.text.trim() } +
            p.sections.filter { it.kind == SectionKind.CAPTION && it.text.isNotBlank() }.map { it.text.trim() }
        )
        .filter { it.isNotBlank() }.joinToString("\n\n")

    /** A quick idea: the first line is the title and the rest goes to notes. No framework yet. */
    fun idea(text: String, now: Instant): ContentPiece? {
        val t = text.trim()
        if (t.isEmpty()) return null
        val title = t.lineSequence().first().trim().take(TITLE_MAX)
        val rest = t.substringAfter('\n', "").trim().take(SECTION_MAX)
        return ContentPiece(
            0, title,
            guessFormat(
                t,
            ),
            ContentStage.IDEA, Platform.INSTAGRAM, null, emptyList(), rest, null, null, createdAt = now, updatedAt = now,
        )
    }

    /** Words in the idea hint at where it goes; a reel when nothing does. */
    fun guessFormat(text: String): ContentFormat {
        val t = text.lowercase()
        return when {
            Regex("\\bcarousel|\\bslides?\\b").containsMatchIn(t) -> ContentFormat.CAROUSEL
            Regex("\\byoutube\\b|\\blong video|\\bvlog\\b").containsMatchIn(t) -> ContentFormat.YOUTUBE
            Regex("\\b(linkedin|thread|tweet|post)\\b").containsMatchIn(t) -> ContentFormat.POST
            Regex("\\b(exam|upsc|neet|jee|mcq|syllabus)\\b").containsMatchIn(t) -> ContentFormat.EXAM
            else -> ContentFormat.REEL
        }
    }

    /**
     * Lays the piece out in another framework and keeps everything written: text goes to the first
     * empty part of the same kind, the opener to the new opener, and the rest to the notes.
     */
    fun reframe(p: ContentPiece, f: Framework): ContentPiece {
        if (p.framework == f) return p
        val left = p.sections.filter { it.text.isNotBlank() }.toMutableList()
        val fresh = template(f).map { s ->
            val match = left.firstOrNull { it.kind == s.kind } ?: left.firstOrNull { s.kind.opens && it.kind.opens }
            if (match != null) {
                left.remove(match)
                s.copy(text = match.text)
            } else {
                s
            }
        }
        val extra = left.joinToString("\n\n") { it.text.trim() }
        val notes = listOf(p.notes, extra).filter { it.isNotBlank() }.joinToString("\n\n").take(SECTION_MAX)
        val format = if (p.framework == null && !p.written) f.format else p.format
        val stage = if (p.stage == ContentStage.IDEA) ContentStage.SCRIPT else p.stage
        return p.copy(framework = f, sections = fresh, notes = notes, format = format, stage = fit(format, stage))
    }

    fun setFormat(p: ContentPiece, format: ContentFormat): ContentPiece = p.copy(format = format, stage = fit(format, p.stage))

    /** The closest stage the format has: a post has no filming, so "filmed" becomes "ready". */
    private fun fit(format: ContentFormat, stage: ContentStage): ContentStage =
        if (stage in stages(format)) stage else stages(format).last { it.ordinal <= stage.ordinal }

    /** Adds one more of the framework's repeatable part, after the last one. */
    fun addPart(p: ContentPiece): ContentPiece {
        val kind = p.framework?.more ?: return p
        val at = p.sections.indexOfLast { it.kind == kind }.let { if (it < 0) p.sections.size else it + 1 }
        return p.copy(sections = p.sections.toMutableList().apply { add(at, ScriptSection(kind, "")) })
    }

    /** Removes a repeated part; a framework always keeps at least one of each. */
    fun removePart(p: ContentPiece, index: Int): ContentPiece {
        val kind = p.sections.getOrNull(index)?.kind ?: return p
        if (p.sections.count { it.kind == kind } <= 1) return p
        return p.copy(sections = p.sections.filterIndexed { i, _ -> i != index })
    }
}

/** Counts for the Create tab: the week's goal and how it stands. */
data class ContentWeek(val goal: Int, val posted: Int, val scheduled: Int, val streakWeeks: Int)

object ContentPlan {
    const val GOAL_MIN = 1
    const val GOAL_MAX = 14
    const val UP_NEXT = 3
    private const val STALE_IDEA_DAYS = 30L
    private const val STREAK_LOOKBACK = 52
    private const val WEEK = 7L

    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun postedIn(pieces: List<ContentPiece>, from: LocalDate, to: LocalDate): Int =
        pieces.count { p -> p.postedOn?.let { !it.isBefore(from) && !it.isAfter(to) } == true }

    fun week(pieces: List<ContentPiece>, today: LocalDate, goal: Int): ContentWeek {
        val start = weekStart(today)
        val end = start.plusDays(WEEK - 1)
        val scheduled = pieces.count { it.stage != ContentStage.POSTED && it.publishOn != null && !it.publishOn.isBefore(today) && !it.publishOn.isAfter(end) }
        return ContentWeek(goal, postedIn(pieces, start, end), scheduled, streak(pieces, today, goal))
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

    /** Posts still missing for the week once everything scheduled goes out. */
    fun gap(w: ContentWeek): Int = (w.goal - w.posted - w.scheduled).coerceAtLeast(0)

    /**
     * The few pieces to work on next: anything late or due first, then by date, then the ones
     * furthest along. Ideas and posted pieces are listed elsewhere.
     */
    fun upNext(pieces: List<ContentPiece>, limit: Int = UP_NEXT): List<ContentPiece> =
        pieces.filter { it.stage != ContentStage.IDEA && it.stage != ContentStage.POSTED }
            .sortedWith(
                compareBy<ContentPiece, LocalDate?>(nullsLast<LocalDate>()) {
                    it.publishOn
                }.thenByDescending { it.stage.ordinal }.thenByDescending { it.updatedAt },
            )
            .take(limit)

    fun ideas(pieces: List<ContentPiece>): List<ContentPiece> = pieces.filter { it.stage == ContentStage.IDEA }.sortedByDescending { it.createdAt }

    fun posted(pieces: List<ContentPiece>): List<ContentPiece> =
        pieces.filter { it.stage == ContentStage.POSTED }.sortedWith(compareByDescending<ContentPiece, LocalDate?>(nullsLast<LocalDate>()) { it.postedOn })

    fun dueToday(pieces: List<ContentPiece>, today: LocalDate): List<ContentPiece> = pieces.filter { it.stage != ContentStage.POSTED && it.publishOn == today }

    fun overdue(pieces: List<ContentPiece>, today: LocalDate): List<ContentPiece> =
        pieces.filter { it.stage != ContentStage.POSTED && it.publishOn?.isBefore(today) == true }

    fun staleIdeas(pieces: List<ContentPiece>, today: LocalDate, zone: ZoneId): List<ContentPiece> =
        pieces.filter { it.stage == ContentStage.IDEA && ChronoUnit.DAYS.between(it.createdAt.atZone(zone).toLocalDate(), today) >= STALE_IDEA_DAYS }
}
