package app.assistant.notify

import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.engine.study.TimerPhase
import app.assistant.domain.port.StudyStore
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * Which study notifications should be queued: the daily study reminder (only while today's slots are
 * not all ticked), a class starting in ten minutes, and the end of the running timer phase.
 * Reference keys hold ids, dates and times only.
 */
object StudyAlarms {
    fun planRef(planId: Long, day: LocalDate) = "study:$planId:$day"

    fun classRef(id: Long, day: LocalDate) = "class:$id:$day"

    fun timerRef(phase: TimerPhase, end: Instant) = "timer:${phase.name}:${end.toEpochMilli()}"

    suspend fun wanted(store: StudyStore, today: LocalDate, zone: ZoneId, now: Instant): Map<String, Instant> {
        val out = HashMap<String, Instant>()
        val days = listOf(today, today.plusDays(1))
        for (p in store.plansNow()) {
            val m = p.remindMinute ?: continue
            val logs = store.logsNow(p.id)
            for (d in days) {
                val slots = StudyPlanner.day(p, d).slots
                val done = logs.filter { it.day == d }.map { it.key }.toSet()
                if (slots.isEmpty() || slots.all { it.key in done }) continue
                val due = d.atTime(LocalTime.of(m / MIN_PER_HOUR, m % MIN_PER_HOUR)).atZone(zone).toInstant()
                if (due.isAfter(now)) out[planRef(p.id, d)] = due
            }
        }
        for (c in store.classesNow()) {
            for (d in days.filter { it.dayOfWeek == c.day }) {
                val due = d.atStartOfDay(zone).toInstant().plus(Duration.ofMinutes((c.startMinute - CLASS_LEAD_MIN).toLong()))
                if (due.isAfter(now)) out[classRef(c.id, d)] = due
            }
        }
        store.timerNow()?.let { t ->
            val end = t.endsAt
            if (t.phase != TimerPhase.IDLE && end != null && end.isAfter(now.minus(LATE))) out[timerRef(t.phase, end)] = end
        }
        return out
    }

    private const val MIN_PER_HOUR = 60
    private const val CLASS_LEAD_MIN = 10
    private val LATE: Duration = Duration.ofMinutes(5)
}
