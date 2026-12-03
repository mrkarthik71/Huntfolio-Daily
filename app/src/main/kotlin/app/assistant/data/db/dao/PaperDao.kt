package app.assistant.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.assistant.data.db.entity.ReadItemEntity
import app.assistant.data.db.entity.TaxEntryEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PaperDao {
    @Query("SELECT * FROM tax_entry ORDER BY paid_on DESC, id DESC")
    fun taxEntries(): Flow<List<TaxEntryEntity>>

    @Upsert
    suspend fun upsertTax(e: TaxEntryEntity): Long

    @Query("DELETE FROM tax_entry WHERE id = :id")
    suspend fun deleteTax(id: Long)

    @Query("SELECT * FROM read_item ORDER BY added_on DESC, id DESC")
    fun readItems(): Flow<List<ReadItemEntity>>

    @Upsert
    suspend fun upsertRead(e: ReadItemEntity): Long

    @Query("UPDATE read_item SET read_on = :on WHERE id = :id")
    suspend fun setRead(id: Long, on: String?)

    @Query("DELETE FROM read_item WHERE id = :id")
    suspend fun deleteRead(id: Long)
}
