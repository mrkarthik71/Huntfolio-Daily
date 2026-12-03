package app.assistant.domain.port

import app.assistant.domain.engine.study.StudyLogEntry
import app.assistant.domain.engine.study.StudyPlan
import kotlinx.coroutines.flow.Flow
import java.time.DayOfWeek
import java.time.LocalDate

/** A class in the weekly college or coaching timetable. Times are minutes after midnight. */
data class ClassSlot(val id: Long, val day: DayOfWeek, val startMinute: Int, val endMinute: Int, val title: String, val place: String)

/** Study plans, the slots the User ticked off, and the weekly class timetable. Kept on the device only. */
interface StudyStore {
    fun plans(): Flow<List<StudyPlan>>

    suspend fun savePlan(plan: StudyPlan): Long

    suspend fun deletePlan(id: Long)

    fun logs(planId: Long): Flow<List<StudyLogEntry>>

    suspend fun setDone(planId: Long, day: LocalDate, key: String, subject: String?, minutes: Int, done: Boolean)

    /** Adds timer minutes for [subject] on [day] (kept under one key per subject and day). */
    suspend fun addTimerMinutes(planId: Long, day: LocalDate, subject: String, minutes: Int)

    fun timer(): Flow<app.assistant.domain.engine.study.StudyTimer?>

    suspend fun timerNow(): app.assistant.domain.engine.study.StudyTimer?

    /** Null clears the timer. */
    suspend fun saveTimer(timer: app.assistant.domain.engine.study.StudyTimer?)

    fun classes(): Flow<List<ClassSlot>>

    suspend fun saveClass(slot: ClassSlot): Long

    suspend fun deleteClass(id: Long)

    suspend fun plansNow(): List<StudyPlan>

    suspend fun classesNow(): List<ClassSlot>

    suspend fun logsNow(planId: Long): List<StudyLogEntry>
}
