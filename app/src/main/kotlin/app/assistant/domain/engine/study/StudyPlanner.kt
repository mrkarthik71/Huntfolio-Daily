package app.assistant.domain.engine.study

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Which exam the plan is for; it sets the mock-test length. Subject names come from the screen. */
enum class ExamKind(val mockMinutes: Int) {
    UPSC(120),
    NEET(200),
    JEE(180),
    COLLEGE(90),
    CUSTOM(90),
}

/** A subject and how much of the study time it gets compared with the others (1 to 5). */
data class StudySubject(val name: String, val weight: Int)

data class StudyPlan(
    val id: Long,
    val name: String,
    val kind: ExamKind,
    val startOn: LocalDate,
    val examOn: LocalDate,
    val minutesPerDay: Int,
    val subjects: List<StudySubject>,
    /** Something done every day, such as the newspaper for UPSC; blank for none. */
    val daily: String,
    val dailyMinutes: Int,
    /** One day a week goes to revising that week; null for none. */
    val reviewDay: DayOfWeek?,
    /** Daily study reminder, minutes after midnight; null for none. */
    val remindMinute: Int? = null,
)

enum class StudyPhase { LEARN, REVISE, MOCK }

enum class SlotKind { STUDY, REVISE, DAILY, MOCK, WEEKLY_REVIEW }

data class StudySlot(val kind: SlotKind, val subject: String?, val minutes: Int) {
    /** Stable id of this slot within its day, used to tick it off. */
    val key: String get() = kind.name + ":" + (subject ?: "")
}

data class StudyDay(val date: LocalDate, val phase: StudyPhase?, val slots: List<StudySlot>) {
    val minutes: Int get() = slots.sumOf { it.minutes }
}

data class StudyWeek(val index: Int, val from: LocalDate, val to: LocalDate, val phase: StudyPhase, val minutes: Int, val bySubject: List<Pair<String, Int>>)

/** One ticked-off slot. */
data class StudyLogEntry(val day: LocalDate, val key: String, val subject: String?, val minutes: Int)

data class SubjectProgress(val name: String, val plannedMinutes: Int, val doneMinutes: Int)

data class StudyProgress(val daysLeft: Int, val plannedToDate: Int, val doneToDate: Int, val streak: Int, val subjects: List<SubjectProgress>)

/**
 * Turns an exam date, daily hours and weighted subjects into a day-by-day plan. Rules only:
 * the time to the exam is split into Learn, Revise and Mock phases; subjects follow a weighted
 * rotation so heavy subjects come up more often but never twice in a row; one day a week can be
 * kept for revising that week; the Mock phase alternates full mock tests with fast revision.
 */
object StudyPlanner {
    fun totalDays(plan: StudyPlan): Int = ChronoUnit.DAYS.between(plan.startOn, plan.examOn).toInt().coerceIn(0, MAX_DAYS)

    fun phaseOf(plan: StudyPlan, date: LocalDate): StudyPhase? {
        val total = totalDays(plan)
        val i = ChronoUnit.DAYS.between(plan.startOn, date).toInt()
        if (i < 0 || i >= total) return null
        val (learn, revise) = phaseEnds(total)
        return when {
            i < learn -> StudyPhase.LEARN
            i < revise -> StudyPhase.REVISE
            else -> StudyPhase.MOCK
        }
    }

    fun day(plan: StudyPlan, date: LocalDate): StudyDay {
        val phase = phaseOf(plan, date) ?: return StudyDay(date, null, emptyList())
        val total = totalDays(plan)
        val (learnEnd, reviseEnd) = phaseEnds(total)
        val index = ChronoUnit.DAYS.between(plan.startOn, date).toInt()
        val inPhase = when (phase) {
            StudyPhase.LEARN -> index
            StudyPhase.REVISE -> index - learnEnd
            StudyPhase.MOCK -> index - reviseEnd
        }
        val daily = plan.daily.takeIf { it.isNotBlank() && plan.dailyMinutes > 0 }
        val dailyMin = if (daily != null) plan.dailyMinutes.coerceAtMost(plan.minutesPerDay / 2) else 0
        val study = (plan.minutesPerDay - dailyMin).coerceAtLeast(0)
        val slots = mutableListOf<StudySlot>()
        if (daily != null && dailyMin > 0) slots += StudySlot(SlotKind.DAILY, daily, dailyMin)
        val subjects = plan.subjects.filter { it.name.isNotBlank() && it.weight > 0 }
        when {
            subjects.isEmpty() || study <= 0 -> Unit
            phase != StudyPhase.MOCK && plan.reviewDay == date.dayOfWeek -> slots += StudySlot(SlotKind.WEEKLY_REVIEW, null, study)
            phase == StudyPhase.MOCK && inPhase % 2 == 0 -> {
                val mock = plan.kind.mockMinutes.coerceAtMost(study)
                slots += StudySlot(SlotKind.MOCK, null, mock)
                if (study - mock >= MIN_SLOT) slots += StudySlot(SlotKind.REVISE, null, study - mock)
            }
            else -> {
                val kind = if (phase == StudyPhase.LEARN) SlotKind.STUDY else SlotKind.REVISE
                val perDay = perDay(study) + if (phase == StudyPhase.LEARN) 0 else 1
                // Count only study days in the rotation so the review day does not skip a subject.
                val n = studyDayNumber(plan, date, phase, inPhase)
                val picked = pick(subjects, n, perDay)
                split(study, picked.size).forEachIndexed { k, m -> slots += StudySlot(kind, picked[k], m) }
            }
        }
        return StudyDay(date, phase, slots)
    }

    fun days(plan: StudyPlan, from: LocalDate, count: Int): List<StudyDay> =
        (0 until count).map { from.plusDays(it.toLong()) }.filter { phaseOf(plan, it) != null }.map { day(plan, it) }

    fun weeks(plan: StudyPlan): List<StudyWeek> {
        val total = totalDays(plan)
        return (0 until total step DAYS_IN_WEEK).take(MAX_WEEKS).mapIndexed { w, start ->
            val days = (start until minOf(start + DAYS_IN_WEEK, total)).map { day(plan, plan.startOn.plusDays(it.toLong())) }
            val bySubject = linkedMapOf<String, Int>()
            days.flatMap { it.slots }.filter { it.subject != null && it.kind != SlotKind.DAILY }.forEach {
                bySubject[it.subject!!] = (bySubject[it.subject] ?: 0) + it.minutes
            }
            StudyWeek(
                index = w + 1,
                from = days.first().date,
                to = days.last().date,
                phase = days.groupingBy { it.phase!! }.eachCount().maxBy { it.value }.key,
                minutes = days.sumOf { it.minutes },
                bySubject = bySubject.entries.sortedByDescending { it.value }.map { it.key to it.value },
            )
        }
    }

    fun progress(plan: StudyPlan, logs: List<StudyLogEntry>, today: LocalDate): StudyProgress {
        val total = totalDays(plan)
        val upTo = minOf(ChronoUnit.DAYS.between(plan.startOn, today).toInt() + 1, total).coerceAtLeast(0)
        val planned = (0 until upTo).map { day(plan, plan.startOn.plusDays(it.toLong())) }
        val inRange = logs.filter { !it.day.isBefore(plan.startOn) && !it.day.isAfter(today) }
        val plannedBySubject = linkedMapOf<String, Int>()
        plan.subjects.forEach { plannedBySubject[it.name] = 0 }
        planned.flatMap { it.slots }.filter { it.kind == SlotKind.STUDY || it.kind == SlotKind.REVISE }.forEach { s ->
            s.subject?.let { plannedBySubject[it] = (plannedBySubject[it] ?: 0) + s.minutes }
        }
        val counted = countedLogs(inRange)
        val doneBySubject = counted.filter { it.subject != null }.groupBy { it.subject!! }.mapValues { e -> e.value.sumOf { it.minutes } }
        val daysWithStudy = inRange.map { it.day }.toSet()
        var d = if (today in daysWithStudy) today else today.minusDays(1)
        var streak = 0
        while (d in daysWithStudy) {
            streak++
            d = d.minusDays(1)
        }
        return StudyProgress(
            daysLeft = ChronoUnit.DAYS.between(today, plan.examOn).toInt().coerceAtLeast(0),
            plannedToDate = planned.sumOf { it.minutes },
            doneToDate = counted.sumOf { it.minutes },
            streak = streak,
            subjects = plannedBySubject.map { (name, m) -> SubjectProgress(name, m, doneBySubject[name] ?: 0) },
        )
    }

    /** Key for minutes added by the study timer; a ticked slot of the same subject that day is not counted twice. */
    fun timerKey(subject: String): String = TIMER_PREFIX + subject

    fun isTimerKey(key: String): Boolean = key.startsWith(TIMER_PREFIX)

    /** Per day and subject, ticked slots and timer minutes overlap: keep whichever is larger. */
    internal fun countedLogs(logs: List<StudyLogEntry>): List<StudyLogEntry> {
        val (withSubject, without) = logs.partition { it.subject != null }
        val merged = withSubject.groupBy { it.day to it.subject }.map { (k, list) ->
            val (timer, ticked) = list.partition { isTimerKey(it.key) }
            val m = maxOf(timer.sumOf { it.minutes }, ticked.sumOf { it.minutes })
            StudyLogEntry(k.first, list.first().key, k.second, m)
        }
        return without + merged
    }

    /** Learn ends at the first index, Revise at the second; Mock runs to the exam. Short plans revise sooner. */
    private fun phaseEnds(total: Int): Pair<Int, Int> {
        val (learn, revise) = if (total >= LONG_PLAN_DAYS) LONG_SPLIT else SHORT_SPLIT
        val l = (total * learn / PERCENT)
        val r = (total * (learn + revise) / PERCENT)
        return l to r
    }

    private fun perDay(study: Int): Int = when {
        study <= ONE_SUBJECT_MAX -> 1
        study <= TWO_SUBJECTS_MAX -> 2
        else -> 3
    }

    private fun studyDayNumber(plan: StudyPlan, date: LocalDate, phase: StudyPhase, inPhase: Int): Int {
        if (plan.reviewDay == null || phase == StudyPhase.MOCK) return inPhase
        val phaseStart = date.minusDays(inPhase.toLong())
        val reviews = (0 until inPhase).count { phaseStart.plusDays(it.toLong()).dayOfWeek == plan.reviewDay }
        return inPhase - reviews
    }

    /** Smooth weighted round-robin: heavy subjects appear more often, spread out, and the order never changes. */
    internal fun rotation(subjects: List<StudySubject>): List<String> {
        val total = subjects.sumOf { it.weight }
        val current = IntArray(subjects.size)
        return List(total) {
            subjects.indices.forEach { i -> current[i] += subjects[i].weight }
            val best = subjects.indices.maxBy { current[it] }
            current[best] -= total
            subjects[best].name
        }
    }

    private fun pick(subjects: List<StudySubject>, n: Int, perDay: Int): List<String> {
        val cycle = rotation(subjects)
        val want = perDay.coerceAtMost(subjects.size)
        val out = linkedSetOf<String>()
        var i = n * perDay
        var guard = 0
        while (out.size < want && guard < cycle.size * 2) {
            out += cycle[Math.floorMod(i, cycle.size)]
            i++
            guard++
        }
        return out.toList()
    }

    /** Splits minutes into [parts] blocks rounded to 15 minutes; the rest goes to the first block. */
    private fun split(minutes: Int, parts: Int): List<Int> {
        if (parts <= 0) return emptyList()
        val each = (minutes / parts / ROUND) * ROUND
        if (each == 0) return listOf(minutes)
        return List(parts) { if (it == 0) minutes - each * (parts - 1) else each }
    }

    const val MAX_DAYS = 1_100
    private const val TIMER_PREFIX = "TIMER:"
    private const val MAX_WEEKS = 160
    private const val DAYS_IN_WEEK = 7
    private const val LONG_PLAN_DAYS = 60
    private const val PERCENT = 100
    private val LONG_SPLIT = 65 to 25
    private val SHORT_SPLIT = 50 to 30
    private const val ONE_SUBJECT_MAX = 120
    private const val TWO_SUBJECTS_MAX = 300
    private const val ROUND = 15
    private const val MIN_SLOT = 30
}
