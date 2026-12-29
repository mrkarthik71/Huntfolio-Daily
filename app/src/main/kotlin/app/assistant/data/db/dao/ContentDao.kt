package app.assistant.data.db.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import app.assistant.data.db.entity.ContentPieceEntity
import app.assistant.data.db.entity.ContentPrefEntity
import app.assistant.data.db.entity.ContentSectionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ContentDao {
    @Query("SELECT * FROM content_piece ORDER BY updated_at DESC, id DESC")
    fun pieces(): Flow<List<ContentPieceEntity>>

    @Query("SELECT * FROM content_piece ORDER BY updated_at DESC, id DESC")
    suspend fun piecesNow(): List<ContentPieceEntity>

    @Query("SELECT * FROM content_section ORDER BY piece_id, position")
    fun sections(): Flow<List<ContentSectionEntity>>

    @Query("SELECT * FROM content_section ORDER BY piece_id, position")
    suspend fun sectionsNow(): List<ContentSectionEntity>

    @Upsert
    suspend fun upsert(e: ContentPieceEntity): Long

    @Insert
    suspend fun insertSections(l: List<ContentSectionEntity>)

    @Query("DELETE FROM content_section WHERE piece_id = :pieceId")
    suspend fun deleteSections(pieceId: Long)

    @Query("DELETE FROM content_piece WHERE id = :id")
    suspend fun deletePiece(id: Long)

    @Query("UPDATE content_piece SET stage = :stage, posted_on = :postedOn, updated_at = :now WHERE id = :id")
    suspend fun setStage(id: Long, stage: String, postedOn: String?, now: Long)

    /** Saves a piece and replaces its script in one go. */
    @Transaction
    suspend fun saveWithSections(e: ContentPieceEntity, sections: List<ContentSectionEntity>): Long {
        val r = upsert(e)
        val id = if (e.id != 0L) e.id else r
        deleteSections(id)
        insertSections(sections.map { it.copy(pieceId = id) })
        return id
    }

    @Transaction
    suspend fun deleteWithSections(id: Long) {
        deleteSections(id)
        deletePiece(id)
    }

    @Query("SELECT week_goal FROM content_pref WHERE id = 1")
    fun weekGoal(): Flow<Int?>

    @Upsert
    suspend fun savePref(e: ContentPrefEntity)
}
