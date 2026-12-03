package app.assistant.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A study plan. Subjects are stored one per line as `weight|name`. */
@Entity(tableName = "study_plan")
data class StudyPlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val kind: String,
    @ColumnInfo(name = "start_on") val startOn: String,
    @ColumnInfo(name = "exam_on") val examOn: String,
    @ColumnInfo(name = "minutes_per_day") val minutesPerDay: Int,
    val subjects: String,
    val daily: String,
    @ColumnInfo(name = "daily_minutes") val dailyMinutes: Int,
    @ColumnInfo(name = "review_day") val reviewDay: Int,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

@Entity(tableName = "study_log", indices = [Index(value = ["plan_id", "day", "slot_key"], unique = true)])
data class StudyLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "plan_id") val planId: Long,
    val day: String,
    @ColumnInfo(name = "slot_key") val slotKey: String,
    val subject: String?,
    val minutes: Int,
)

@Entity(tableName = "class_slot", indices = [Index("day_of_week")])
data class ClassSlotEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "day_of_week") val dayOfWeek: Int,
    @ColumnInfo(name = "start_min") val startMin: Int,
    @ColumnInfo(name = "end_min") val endMin: Int,
    val title: String,
    val place: String,
)
