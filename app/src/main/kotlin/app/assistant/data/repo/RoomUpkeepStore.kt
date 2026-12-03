package app.assistant.data.repo

import androidx.room.withTransaction
import app.assistant.data.db.DbProvider
import app.assistant.data.db.entity.EmergencyCardEntity
import app.assistant.data.db.entity.RenewalEntity
import app.assistant.data.db.entity.SplitExpenseEntity
import app.assistant.data.db.entity.SplitGroupEntity
import app.assistant.data.db.entity.VehicleEntity
import app.assistant.data.db.entity.VehicleLogEntity
import app.assistant.domain.engine.split.SplitExpense
import app.assistant.domain.engine.split.SplitGroup
import app.assistant.domain.engine.upkeep.Renewal
import app.assistant.domain.engine.upkeep.RenewalKind
import app.assistant.domain.engine.upkeep.Vehicle
import app.assistant.domain.engine.upkeep.VehicleLog
import app.assistant.domain.engine.upkeep.VehicleLogKind
import app.assistant.domain.model.Paise
import app.assistant.domain.port.EmergencyCard
import app.assistant.domain.port.UpkeepStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/** Room-backed [UpkeepStore]. Text is trimmed and length-limited on the way in. */
@Suppress("TooManyFunctions")
class RoomUpkeepStore @Inject constructor(private val holder: DbProvider) : UpkeepStore {
    private val dao get() = holder.database().upkeepDao()

    override fun renewals(): Flow<List<Renewal>> = dao.renewals().map { l ->
        l.mapNotNull { e ->
            val kind = runCatching { RenewalKind.valueOf(e.kind) }.getOrNull() ?: return@mapNotNull null
            Renewal(e.id, kind, e.title, LocalDate.parse(e.dueOn), e.amountPaise?.let(::Paise), e.repeatDays, e.leadDays, e.note, e.vehicleId)
        }
    }

    override suspend fun saveRenewal(r: Renewal): Long = keep(
        r.id,
        dao.upsertRenewal(
            RenewalEntity(
                r.id,
                r.kind.name,
                clean(r.title, SHORT),
                r.dueOn.toString(),
                r.amount?.value?.coerceIn(0, MAX_PAISE),
                r.repeatDays?.coerceIn(1, MAX_REPEAT),
                r.leadDays.coerceIn(0, MAX_LEAD),
                clean(r.note, NOTE),
                r.vehicleId,
            ),
        ),
    )

    override suspend fun deleteRenewal(id: Long) = dao.deleteRenewal(id)

    override fun vehicles(): Flow<List<Vehicle>> = dao.vehicles().map { l ->
        l.map {
            Vehicle(it.id, it.name, it.bike, it.regNo, it.serviceEveryKm, it.serviceEveryMonths, it.lastServiceOn?.let(LocalDate::parse), it.lastServiceKm)
        }
    }

    override suspend fun saveVehicle(v: Vehicle): Long = keep(
        v.id,
        dao.upsertVehicle(
            VehicleEntity(
                v.id,
                clean(v.name, SHORT),
                v.bike,
                clean(v.regNo, REG),
                v.serviceEveryKm.coerceIn(0, MAX_KM),
                v.serviceEveryMonths.coerceIn(0, MAX_MONTHS),
                v.lastServiceOn?.toString(),
                v.lastServiceKm?.coerceIn(0, MAX_KM),
            ),
        ),
    )

    override suspend fun deleteVehicle(id: Long) = holder.database().withTransaction {
        dao.deleteLogsOf(id)
        dao.unlinkRenewals(id)
        dao.deleteVehicle(id)
    }

    override fun vehicleLogs(): Flow<List<VehicleLog>> = dao.logs().map { l ->
        l.mapNotNull { e ->
            val kind = runCatching { VehicleLogKind.valueOf(e.kind) }.getOrNull() ?: return@mapNotNull null
            VehicleLog(e.id, e.vehicleId, LocalDate.parse(e.on), kind, e.odometerKm, e.amountPaise?.let(::Paise), e.note)
        }
    }

    override suspend fun saveLog(l: VehicleLog): Long = keep(
        l.id,
        dao.upsertLog(
            VehicleLogEntity(
                l.id,
                l.vehicleId,
                l.on.toString(),
                l.kind.name,
                l.odometerKm?.coerceIn(0, MAX_KM),
                l.amount?.value?.coerceIn(0, MAX_PAISE),
                clean(l.note, SHORT),
            ),
        ),
    )

    override suspend fun deleteLog(id: Long) = dao.deleteLog(id)

    override fun groups(): Flow<List<SplitGroup>> = dao.groups().map { l ->
        l.map { SplitGroup(it.id, it.name, it.members.lines().filter(String::isNotBlank), LocalDate.parse(it.createdOn), it.closed) }
    }

    override suspend fun saveGroup(g: SplitGroup): Long {
        val members = g.members.map { clean(it, NAME) }.filter { it.isNotBlank() }.distinctBy { it.lowercase() }.take(MAX_MEMBERS)
        return keep(g.id, dao.upsertGroup(SplitGroupEntity(g.id, clean(g.name, SHORT), members.joinToString("\n"), g.createdOn.toString(), g.closed)))
    }

    override suspend fun deleteGroup(id: Long) = holder.database().withTransaction {
        dao.deleteExpensesOf(id)
        dao.deleteGroup(id)
    }

    override fun expenses(): Flow<List<SplitExpense>> = dao.expenses().map { l ->
        l.map { e ->
            val shares = e.shares.lines().mapNotNull { line ->
                val p = line.substringBefore('|').toLongOrNull() ?: return@mapNotNull null
                line.substringAfter('|') to p
            }.toMap()
            SplitExpense(e.id, e.groupId, e.title, e.payer, Paise(e.amountPaise), LocalDate.parse(e.on), shares)
        }
    }

    override suspend fun saveExpense(e: SplitExpense): Long = keep(
        e.id,
        dao.upsertExpense(
            SplitExpenseEntity(
                e.id,
                e.groupId,
                clean(e.title, SHORT),
                clean(e.payer, NAME),
                e.amount.value.coerceIn(0, MAX_PAISE),
                e.on.toString(),
                e.shares.entries.joinToString("\n") { "${it.value.coerceIn(0, MAX_PAISE)}|${clean(it.key, NAME)}" },
            ),
        ),
    )

    override suspend fun deleteExpense(id: Long) = dao.deleteExpense(id)

    override fun emergency(): Flow<EmergencyCard> = dao.emergency().map { e ->
        if (e == null) {
            EmergencyCard()
        } else {
            EmergencyCard(e.name, e.bloodGroup, e.allergies, e.conditions, e.medicines, e.contacts, e.doctor, e.insurance, e.notes, e.onLockScreen)
        }
    }

    override suspend fun saveEmergency(card: EmergencyCard) = dao.upsertEmergency(
        EmergencyCardEntity(
            1,
            clean(card.name, SHORT),
            clean(card.bloodGroup, REG),
            clean(card.allergies, NOTE),
            clean(card.conditions, NOTE),
            clean(card.medicines, NOTE),
            card.contacts.trim().take(NOTE),
            clean(card.doctor, SHORT),
            clean(card.insurance, SHORT),
            card.notes.trim().take(NOTE),
            card.onLockScreen,
        ),
    )

    private fun keep(existing: Long, result: Long): Long = if (existing != 0L) existing else result

    private fun clean(s: String, max: Int) = s.replace('\n', ' ').replace('|', '/').trim().take(max)

    private companion object {
        const val SHORT = 80
        const val NAME = 40
        const val REG = 20
        const val NOTE = 600
        const val MAX_PAISE = 100_000_000_000L
        const val MAX_REPEAT = 3_650
        const val MAX_LEAD = 180
        const val MAX_KM = 2_000_000
        const val MAX_MONTHS = 60
        const val MAX_MEMBERS = 30
    }
}
