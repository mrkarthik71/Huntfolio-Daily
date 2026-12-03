package app.assistant.data.repo

import app.assistant.data.db.DbProvider
import app.assistant.data.db.entity.ReadItemEntity
import app.assistant.data.db.entity.TaxEntryEntity
import app.assistant.domain.engine.reading.ReadItem
import app.assistant.domain.engine.reading.ReadLaterRules
import app.assistant.domain.engine.tax.TaxEntry
import app.assistant.domain.engine.tax.TaxSection
import app.assistant.domain.model.Paise
import app.assistant.domain.port.PaperStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/** Room-backed [PaperStore]. Text is trimmed and length-limited on the way in. */
class RoomPaperStore @Inject constructor(private val holder: DbProvider) : PaperStore {
    private val dao get() = holder.database().paperDao()

    override fun taxEntries(): Flow<List<TaxEntry>> = dao.taxEntries().map { l ->
        l.mapNotNull { e ->
            val s = runCatching { TaxSection.valueOf(e.section) }.getOrNull() ?: return@mapNotNull null
            TaxEntry(e.id, e.fy, s, e.title, Paise(e.amountPaise), LocalDate.parse(e.paidOn))
        }
    }

    override suspend fun saveTax(e: TaxEntry): Long {
        val id = dao.upsertTax(
            TaxEntryEntity(e.id, e.fy, e.section.name, clean(e.title, TITLE), e.amount.value.coerceIn(0, MAX_PAISE), e.on.toString()),
        )
        return if (e.id != 0L) e.id else id
    }

    override suspend fun deleteTax(id: Long) = dao.deleteTax(id)

    override fun readItems(): Flow<List<ReadItem>> = dao.readItems().map { l ->
        l.map { e -> ReadItem(e.id, e.url, e.title, LocalDate.parse(e.addedOn), e.readOn?.let(LocalDate::parse), e.note) }
    }

    override suspend fun saveRead(item: ReadItem): Long {
        val url = item.url.trim().take(ReadLaterRules.MAX_URL)
        require(ReadLaterRules.isWebLink(url)) { "not a web link" }
        val id = dao.upsertRead(
            ReadItemEntity(item.id, url, clean(item.title, ReadLaterRules.MAX_TITLE), item.addedOn.toString(), item.readOn?.toString(), clean(item.note, NOTE)),
        )
        return if (item.id != 0L) item.id else id
    }

    override suspend fun setRead(id: Long, on: LocalDate?) = dao.setRead(id, on?.toString())

    override suspend fun deleteRead(id: Long) = dao.deleteRead(id)

    private fun clean(s: String, max: Int) = s.replace('\n', ' ').trim().take(max)

    private companion object {
        const val TITLE = 80
        const val NOTE = 300
        const val MAX_PAISE = 100_000_000_00L
    }
}
