package app.assistant.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "content_piece")
data class ContentPieceEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val format: String,
    val stage: String,
    val platform: String,
    val framework: String?,
    val notes: String,
    @ColumnInfo(name = "publish_on") val publishOn: String?,
    @ColumnInfo(name = "posted_on") val postedOn: String?,
    @ColumnInfo(name = "study_plan_id") val studyPlanId: Long?,
    val subject: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

@Entity(tableName = "content_section", indices = [Index(value = ["piece_id"])])
data class ContentSectionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "piece_id") val pieceId: Long,
    val position: Int,
    val kind: String,
    val text: String,
)

@Entity(tableName = "content_pref")
data class ContentPrefEntity(@PrimaryKey val id: Int = 1, @ColumnInfo(name = "week_goal") val weekGoal: Int)
