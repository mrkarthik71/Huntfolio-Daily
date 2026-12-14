package app.assistant.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "thread_post", indices = [Index(value = ["ref_key"], unique = true)])
data class ThreadPostEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "ref_key") val refKey: String,
    val kind: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    val title: String,
    val body: String,
    val route: String?,
    @ColumnInfo(name = "draft_to") val draftTo: String?,
    @ColumnInfo(name = "draft_text") val draftText: String?,
    val state: String,
    @ColumnInfo(name = "snoozed_until") val snoozedUntil: String?,
)

@Entity(tableName = "companion_pref")
data class CompanionPrefEntity(@PrimaryKey val id: Int = 1, @ColumnInfo(name = "drafts_on") val draftsOn: Boolean)
