package app.assistant.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import app.assistant.data.db.entity.ClassSlotEntity
import app.assistant.data.db.entity.StudyLogEntity
import app.assistant.data.db.entity.StudyPlanEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface StudyDao {
    @Query("SELECT * FROM study_plan ORDER BY created_at DESC, id DESC")
    fun plans(): Flow<List<StudyPlanEntity>>

    @Upsert
    suspend fun upsertPlan(p: StudyPlanEntity): Long

    @Query("DELETE FROM study_plan WHERE id = :id")
    suspend fun deletePlan(id: Long)

    @Query("DELETE FROM study_log WHERE plan_id = :planId")
    suspend fun deleteLogs(planId: Long)

    @Query("SELECT * FROM study_log WHERE plan_id = :planId ORDER BY day")
    fun logs(planId: Long): Flow<List<StudyLogEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertLog(l: StudyLogEntity)

    @Query("DELETE FROM study_log WHERE plan_id = :planId AND day = :day AND slot_key = :key")
    suspend fun deleteLog(planId: Long, day: String, key: String)

    @Query("SELECT minutes FROM study_log WHERE plan_id = :planId AND day = :day AND slot_key = :key")
    suspend fun logMinutes(planId: Long, day: String, key: String): Int?

    @Query("SELECT * FROM study_timer WHERE id = 1")
    fun timer(): Flow<app.assistant.data.db.entity.StudyTimerEntity?>

    @Query("SELECT * FROM study_timer WHERE id = 1")
    suspend fun timerNow(): app.assistant.data.db.entity.StudyTimerEntity?

    @Upsert
    suspend fun upsertTimer(t: app.assistant.data.db.entity.StudyTimerEntity)

    @Query("DELETE FROM study_timer")
    suspend fun deleteTimer()

    @Query("SELECT * FROM class_slot ORDER BY day_of_week, start_min")
    fun classes(): Flow<List<ClassSlotEntity>>

    @Upsert
    suspend fun upsertClass(c: ClassSlotEntity): Long

    @Query("DELETE FROM class_slot WHERE id = :id")
    suspend fun deleteClass(id: Long)
}
