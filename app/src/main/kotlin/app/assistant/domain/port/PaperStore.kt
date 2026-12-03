package app.assistant.domain.port

import app.assistant.domain.engine.reading.ReadItem
import app.assistant.domain.engine.tax.TaxEntry
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Tax payments the User recorded and links saved to read later. */
interface PaperStore {
    fun taxEntries(): Flow<List<TaxEntry>>

    suspend fun saveTax(e: TaxEntry): Long

    suspend fun deleteTax(id: Long)

    fun readItems(): Flow<List<ReadItem>>

    suspend fun saveRead(item: ReadItem): Long

    suspend fun setRead(id: Long, on: LocalDate?)

    suspend fun deleteRead(id: Long)
}
