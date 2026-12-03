package app.assistant.domain.port

import app.assistant.domain.engine.split.SplitExpense
import app.assistant.domain.engine.split.SplitGroup
import app.assistant.domain.engine.upkeep.Renewal
import app.assistant.domain.engine.upkeep.Vehicle
import app.assistant.domain.engine.upkeep.VehicleLog
import kotlinx.coroutines.flow.Flow

/** Medical and contact details to show in an emergency. Kept on the phone only; nothing is sent. */
data class EmergencyCard(
    val name: String = "",
    val bloodGroup: String = "",
    val allergies: String = "",
    val conditions: String = "",
    val medicines: String = "",
    val contacts: String = "",
    val doctor: String = "",
    val insurance: String = "",
    val notes: String = "",
    /** Show it on the app's lock screen so someone helping can read it without unlocking. */
    val onLockScreen: Boolean = false,
) {
    val isEmpty: Boolean get() = listOf(name, bloodGroup, allergies, conditions, medicines, contacts, doctor, insurance, notes).all { it.isBlank() }
}

/** Renewals, vehicles, shared-expense groups and the emergency card. */
@Suppress("TooManyFunctions") // four small collections behind one store
interface UpkeepStore {
    fun renewals(): Flow<List<Renewal>>

    suspend fun saveRenewal(r: Renewal): Long

    suspend fun deleteRenewal(id: Long)

    fun vehicles(): Flow<List<Vehicle>>

    suspend fun saveVehicle(v: Vehicle): Long

    suspend fun deleteVehicle(id: Long)

    fun vehicleLogs(): Flow<List<VehicleLog>>

    suspend fun saveLog(l: VehicleLog): Long

    suspend fun deleteLog(id: Long)

    fun groups(): Flow<List<SplitGroup>>

    suspend fun saveGroup(g: SplitGroup): Long

    suspend fun deleteGroup(id: Long)

    fun expenses(): Flow<List<SplitExpense>>

    suspend fun saveExpense(e: SplitExpense): Long

    suspend fun deleteExpense(id: Long)

    fun emergency(): Flow<EmergencyCard>

    suspend fun saveEmergency(card: EmergencyCard)
}
