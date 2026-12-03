package app.assistant.domain.engine.report

import app.assistant.domain.engine.study.StudyLogEntry
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.model.FocusSession
import app.assistant.domain.model.Habit
import app.assistant.domain.model.HabitCheck
import app.assistant.domain.model.MoodEntry
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/** One week (Monday to Sunday) of the User's life, counted by rules. Numbers only. */
data class WeeklyReport(
    val from: LocalDate,
    val to: LocalDate,
    val studyMinutes: Int,
    val studyMinutesBefore: Int,
    val studyDays: Int,
    val focusMinutes: Int,
    val focusSessions: Int,
    val habitDone: Int,
    val habitPlanned: Int,
    val spentPaise: Long,
    val spentBeforePaise: Long,
    val moodAverageTenths: Int?,
    val moodDays: Int,
    val readCount: Int,
    val unreadCount: Int,
) {
    val habitPercent: Int? get() = if (habitPlanned > 0) habitDone * PERCENT / habitPlanned else null

    /** Facts safe to send for AI wording: counts and rupees only, no titles. */
    fun numbers(): Map<String, String> = buildMap {
        put("study_minutes", studyMinutes.toString())
        put("study_minutes_last_week", studyMinutesBefore.toString())
        put("study_days", studyDays.toString())
        put("focus_minutes", focusMinutes.toString())
        put("focus_sessions", focusSessions.toString())
        put("habits_done", habitDone.toString())
        put("habits_planned", habitPlanned.toString())
        habitPercent?.let { put("habits_percent", it.toString()) }
        put("spent_rupees", (spentPaise / PAISE).toString())
        put("spent_rupees_last_week", (spentBeforePaise / PAISE).toString())
        moodAverageTenths?.let { put("mood_average_out_of_5", "${it / TEN}.${it % TEN}") }
        put("links_read", readCount.toString())
        put("links_unread", unreadCount.toString())
    }

    private companion object {
        const val PERCENT = 100
        const val PAISE = 100
        const val TEN = 10
    }
}

object WeeklyReports {
    fun weekOf(date: LocalDate): Pair<LocalDate, LocalDate> {
        val from = date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return from to from.plusDays(DAYS - 1)
    }

    /** Study minutes in [from]..[to], with ticked slots and timer minutes not counted twice. */
    fun studyMinutes(logs: List<StudyLogEntry>, from: LocalDate, to: LocalDate): Int =
        StudyPlanner.countedLogs(logs.filter { !it.day.isBefore(from) && !it.day.isAfter(to) }).sumOf { it.minutes }

    fun studyDays(logs: List<StudyLogEntry>, from: LocalDate, to: LocalDate): Int =
        logs.filter { !it.day.isBefore(from) && !it.day.isAfter(to) && it.minutes > 0 }.map { it.day }.toSet().size

    /** Minutes of focus sessions that ended; a running one is left out. */
    fun focusMinutes(sessions: List<FocusSession>): Int =
        sessions.sumOf { s -> s.endedAt?.let { Duration.between(s.startedAt, it).toMinutes().toInt().coerceIn(0, MAX_FOCUS) } ?: 0 }

    /** Habit slots done and planned over the week, counting only days up to [today]. */
    fun habits(habits: List<Habit>, checks: List<HabitCheck>, from: LocalDate, to: LocalDate, today: LocalDate): Pair<Int, Int> {
        var done = 0
        var planned = 0
        var d = from
        val end = minOf(to, today)
        while (!d.isAfter(end)) {
            val (dd, pp) = app.assistant.domain.engine.life.HabitRules.dayProgress(habits, checks, d)
            done += dd
            planned += pp
            d = d.plusDays(1)
        }
        return done to planned
    }

    /** The mood average in tenths (3.6 → 36), or null with no entries. */
    fun moodTenths(moods: List<MoodEntry>): Int? = moods.takeIf { it.isNotEmpty() }?.let { l -> (l.sumOf { it.mood } * TEN + l.size / 2) / l.size }

    private const val DAYS = 7L
    private const val TEN = 10
    private const val MAX_FOCUS = 600
}
