package app.assistant.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Upsert
import app.assistant.data.db.entity.CompanionPrefEntity
import app.assistant.data.db.entity.ThreadPostEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface CompanionDao {
    @Query("SELECT * FROM thread_post ORDER BY created_at, id")
    fun posts(): Flow<List<ThreadPostEntity>>

    /** -1 when a post with the same ref_key exists, so each thing is posted once. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(e: ThreadPostEntity): Long

    @Query("UPDATE thread_post SET state = :state, snoozed_until = NULL WHERE id = :id")
    suspend fun setState(id: Long, state: String)

    @Query("UPDATE thread_post SET snoozed_until = :until WHERE id = :id")
    suspend fun snooze(id: Long, until: String)

    @Query("DELETE FROM thread_post WHERE created_at < :before")
    suspend fun prune(before: Long)

    @Query("SELECT drafts_on FROM companion_pref WHERE id = 1")
    fun draftsOn(): Flow<Boolean?>

    @Upsert
    suspend fun savePref(e: CompanionPrefEntity)
}
