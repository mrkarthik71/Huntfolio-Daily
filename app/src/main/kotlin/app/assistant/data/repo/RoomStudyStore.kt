package app.assistant.data.repo

import app.assistant.data.db.DbProvider
import app.assistant.data.db.entity.ClassSlotEntity
import app.assistant.data.db.entity.StudyLogEntity
import app.assistant.data.db.entity.StudyPlanEntity
import app.assistant.data.db.entity.StudyTimerEntity
import app.assistant.domain.engine.study.ExamKind
import app.assistant.domain.engine.study.StudyLogEntry
import app.assistant.domain.engine.study.StudyPlan
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.engine.study.StudySubject
import app.assistant.domain.engine.study.StudyTimer
import app.assistant.domain.engine.study.TimerPhase
import app.assistant.domain.port.ClassSlot
import app.assistant.domain.port.StudyStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Room-backed [StudyStore]. Names are trimmed and length-limited on the way in. */
class RoomStudyStore @Inject constructor(private val holder: DbProvider, private val time: app.assistant.domain.port.TimeSource) : StudyStore {
    private val dao get() = holder.database().studyDao()

    override fun plans(): Flow<List<StudyPlan>> = dao.plans().map { l -> l.mapNotNull(::toPlan) }

    override suspend fun savePlan(plan: StudyPlan): Long {
        val subjects = plan.subjects.take(MAX_SUBJECTS).joinToString("\n") { s ->
            s.weight.coerceIn(1, MAX_WEIGHT).toString() + "|" + clean(s.name, NAME_MAX)
        }
        val exam = plan.examOn.coerceAtMost(plan.startOn.plusDays(StudyPlanner.MAX_DAYS.toLong()))
        val e = StudyPlanEntity(
            id = plan.id,
            name = clean(plan.name, NAME_MAX),
            kind = plan.kind.name,
            startOn = plan.startOn.toString(),
            examOn = exam.toString(),
            minutesPerDay = plan.minutesPerDay.coerceIn(MIN_DAY, MAX_DAY),
            subjects = subjects,
            daily = clean(plan.daily, NAME_MAX),
            dailyMinutes = plan.dailyMinutes.coerceIn(0, MAX_DAY),
            reviewDay = plan.reviewDay?.value ?: 0,
            createdAt = time.now().toEpochMilli(),
            remindMinute = plan.remindMinute?.coerceIn(0, LAST_MINUTE) ?: -1,
        )
        val r = dao.upsertPlan(e)
        return if (plan.id != 0L) plan.id else r
    }

    override suspend fun deletePlan(id: Long) {
        dao.deleteLogs(id)
        dao.deletePlan(id)
    }

    override fun logs(planId: Long): Flow<List<StudyLogEntry>> =
        dao.logs(planId).map { l -> l.map { StudyLogEntry(LocalDate.parse(it.day), it.slotKey, it.subject, it.minutes) } }

    override suspend fun setDone(planId: Long, day: LocalDate, key: String, subject: String?, minutes: Int, done: Boolean) {
        if (done) {
            dao.insertLog(StudyLogEntity(0, planId, day.toString(), key.take(KEY_MAX), subject?.take(NAME_MAX), minutes.coerceIn(0, MAX_DAY)))
        } else {
            dao.deleteLog(planId, day.toString(), key.take(KEY_MAX))
        }
    }

    override suspend fun addTimerMinutes(planId: Long, day: LocalDate, subject: String, minutes: Int) {
        if (minutes <= 0) return
        val key = StudyPlanner.timerKey(clean(subject, NAME_MAX)).take(KEY_MAX)
        val had = dao.logMinutes(planId, day.toString(), key) ?: 0
        dao.insertLog(StudyLogEntity(0, planId, day.toString(), key, clean(subject, NAME_MAX), (had + minutes).coerceAtMost(MAX_DAY)))
    }

    override fun timer(): Flow<StudyTimer?> = dao.timer().map { it?.let(::toTimer) }

    override suspend fun timerNow(): StudyTimer? = dao.timerNow()?.let(::toTimer)

    override suspend fun saveTimer(timer: StudyTimer?) {
        if (timer == null) {
            dao.deleteTimer()
            return
        }
        dao.upsertTimer(
            StudyTimerEntity(
                1,
                timer.planId,
                clean(timer.subject, NAME_MAX),
                timer.phase.name,
                timer.startedAt?.toEpochMilli(),
                timer.minutes.coerceIn(1, MAX_DAY),
                timer.round.coerceAtLeast(0),
                timer.focusMinutes.coerceIn(1, MAX_DAY),
                timer.breakMinutes.coerceIn(1, MAX_DAY),
                timer.longBreakMinutes.coerceIn(1, MAX_DAY),
            ),
        )
    }

    private fun toTimer(e: StudyTimerEntity): StudyTimer? {
        val phase = runCatching { TimerPhase.valueOf(e.phase) }.getOrNull() ?: return null
        return StudyTimer(e.planId, e.subject, phase, e.startedAt?.let(Instant::ofEpochMilli), e.minutes, e.round, e.focusMin, e.breakMin, e.longMin)
    }

    override suspend fun plansNow(): List<StudyPlan> = plans().first()

    override suspend fun classesNow(): List<ClassSlot> = classes().first()

    override suspend fun logsNow(planId: Long): List<StudyLogEntry> = logs(planId).first()

    override fun classes(): Flow<List<ClassSlot>> = dao.classes().map { l ->
        l.map { ClassSlot(it.id, DayOfWeek.of(it.dayOfWeek), it.startMin, it.endMin, it.title, it.place) }
    }

    override suspend fun saveClass(slot: ClassSlot): Long {
        val start = slot.startMinute.coerceIn(0, LAST_MINUTE)
        val r = dao.upsertClass(
            ClassSlotEntity(
                slot.id,
                slot.day.value,
                start,
                slot.endMinute.coerceIn(start, LAST_MINUTE),
                clean(slot.title, NAME_MAX),
                clean(slot.place, NAME_MAX),
            ),
        )
        return if (slot.id != 0L) slot.id else r
    }

    override suspend fun deleteClass(id: Long) = dao.deleteClass(id)

    private fun toPlan(e: StudyPlanEntity): StudyPlan? {
        val kind = runCatching { ExamKind.valueOf(e.kind) }.getOrNull() ?: return null
        val subjects = e.subjects.lines().mapNotNull { line ->
            val w = line.substringBefore('|').toIntOrNull() ?: return@mapNotNull null
            StudySubject(line.substringAfter('|'), w)
        }
        return StudyPlan(
            e.id,
            e.name,
            kind,
            LocalDate.parse(e.startOn),
            LocalDate.parse(e.examOn),
            e.minutesPerDay,
            subjects,
            e.daily,
            e.dailyMinutes,
            e.reviewDay.takeIf { it in 1..DAYS }?.let(DayOfWeek::of),
            e.remindMinute.takeIf { it >= 0 },
        )
    }

    private fun clean(s: String, max: Int) = s.replace('\n', ' ').replace('|', '/').trim().take(max)

    private companion object {
        const val NAME_MAX = 60
        const val KEY_MAX = 80
        const val MAX_SUBJECTS = 20
        const val MAX_WEIGHT = 5
        const val MIN_DAY = 15
        const val MAX_DAY = 16 * 60
        const val LAST_MINUTE = 24 * 60 - 1
        const val DAYS = 7
    }
}
