package app.assistant.domain.engine.study

import app.assistant.domain.port.StudyStore
import java.time.Instant
import java.time.LocalDate

/**
 * Moves the saved study timer on and records the focus minutes against the plan. When the timer
 * minutes for a subject today reach that subject's slot, the slot is ticked off. Used by the timer
 * screen and by the notification that fires when a round ends, so the minutes count either way.
 */
class StudyTimerKeeper(private val store: StudyStore) {
    suspend fun catchUp(now: Instant, today: LocalDate): StudyTimer? {
        val t = store.timerNow() ?: return null
        val step = PomodoroRules.advance(t, now)
        return if (step.timer != t) apply(t, step, today) else t
    }

    /** Saves [step]'s timer and records its minutes under the subject of [before]. */
    suspend fun apply(before: StudyTimer, step: TimerStep, today: LocalDate): StudyTimer {
        store.saveTimer(step.timer)
        val planId = before.planId
        if (step.focusDone > 0 && planId != null && before.subject.isNotBlank()) {
            val plan = store.plansNow().firstOrNull { it.id == planId }
            if (plan != null) {
                store.addTimerMinutes(planId, today, before.subject, step.focusDone)
                tickIfReached(plan, before.subject, today)
            }
        }
        return step.timer
    }

    private suspend fun tickIfReached(plan: StudyPlan, subject: String, today: LocalDate) {
        val logs = store.logsNow(plan.id).filter { it.day == today }
        val timerMinutes = logs.filter { it.key == StudyPlanner.timerKey(subject) }.sumOf { it.minutes }
        val done = logs.map { it.key }.toSet()
        StudyPlanner.day(plan, today).slots
            .filter { it.subject == subject && it.key !in done && timerMinutes >= it.minutes }
            .forEach { store.setDone(plan.id, today, it.key, it.subject, it.minutes, done = true) }
    }
}
