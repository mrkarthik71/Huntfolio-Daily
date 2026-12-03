package app.assistant.data.db.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import app.assistant.data.db.entity.EmergencyCardEntity
import app.assistant.data.db.entity.RenewalEntity
import app.assistant.data.db.entity.SplitExpenseEntity
import app.assistant.data.db.entity.SplitGroupEntity
import app.assistant.data.db.entity.VehicleEntity
import app.assistant.data.db.entity.VehicleLogEntity
import kotlinx.coroutines.flow.Flow

@Dao
@Suppress("TooManyFunctions") // one DAO for the upkeep tables
interface UpkeepDao {
    @Query("SELECT * FROM renewal ORDER BY due_on, id")
    fun renewals(): Flow<List<RenewalEntity>>

    @Upsert
    suspend fun upsertRenewal(e: RenewalEntity): Long

    @Query("DELETE FROM renewal WHERE id = :id")
    suspend fun deleteRenewal(id: Long)

    @Query("SELECT * FROM vehicle ORDER BY id")
    fun vehicles(): Flow<List<VehicleEntity>>

    @Upsert
    suspend fun upsertVehicle(e: VehicleEntity): Long

    @Query("DELETE FROM vehicle WHERE id = :id")
    suspend fun deleteVehicle(id: Long)

    @Query("DELETE FROM vehicle_log WHERE vehicle_id = :id")
    suspend fun deleteLogsOf(id: Long)

    @Query("UPDATE renewal SET vehicle_id = NULL WHERE vehicle_id = :id")
    suspend fun unlinkRenewals(id: Long)

    @Query("SELECT * FROM vehicle_log ORDER BY `on` DESC, id DESC")
    fun logs(): Flow<List<VehicleLogEntity>>

    @Upsert
    suspend fun upsertLog(e: VehicleLogEntity): Long

    @Query("DELETE FROM vehicle_log WHERE id = :id")
    suspend fun deleteLog(id: Long)

    @Query("SELECT * FROM split_group ORDER BY closed, created_on DESC, id DESC")
    fun groups(): Flow<List<SplitGroupEntity>>

    @Upsert
    suspend fun upsertGroup(e: SplitGroupEntity): Long

    @Query("DELETE FROM split_group WHERE id = :id")
    suspend fun deleteGroup(id: Long)

    @Query("DELETE FROM split_expense WHERE group_id = :id")
    suspend fun deleteExpensesOf(id: Long)

    @Query("SELECT * FROM split_expense ORDER BY `on` DESC, id DESC")
    fun expenses(): Flow<List<SplitExpenseEntity>>

    @Upsert
    suspend fun upsertExpense(e: SplitExpenseEntity): Long

    @Query("DELETE FROM split_expense WHERE id = :id")
    suspend fun deleteExpense(id: Long)

    @Query("SELECT * FROM emergency_card WHERE id = 1")
    fun emergency(): Flow<EmergencyCardEntity?>

    @Upsert
    suspend fun upsertEmergency(e: EmergencyCardEntity)
}
