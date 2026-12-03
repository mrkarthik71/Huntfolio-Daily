package app.assistant.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "renewal")
data class RenewalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val kind: String,
    val title: String,
    @ColumnInfo(name = "due_on") val dueOn: String,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long?,
    @ColumnInfo(name = "repeat_days") val repeatDays: Int?,
    @ColumnInfo(name = "lead_days") val leadDays: Int,
    val note: String,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long?,
)

@Entity(tableName = "vehicle")
data class VehicleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val bike: Boolean,
    @ColumnInfo(name = "reg_no") val regNo: String,
    @ColumnInfo(name = "service_every_km") val serviceEveryKm: Int,
    @ColumnInfo(name = "service_every_months") val serviceEveryMonths: Int,
    @ColumnInfo(name = "last_service_on") val lastServiceOn: String?,
    @ColumnInfo(name = "last_service_km") val lastServiceKm: Int?,
)

@Entity(tableName = "vehicle_log", indices = [Index("vehicle_id")])
data class VehicleLogEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "vehicle_id") val vehicleId: Long,
    val on: String,
    val kind: String,
    @ColumnInfo(name = "odometer_km") val odometerKm: Int?,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long?,
    val note: String,
)

/** Members are stored one per line; the first is always the User. */
@Entity(tableName = "split_group")
data class SplitGroupEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val members: String,
    @ColumnInfo(name = "created_on") val createdOn: String,
    val closed: Boolean,
)

/** Shares are stored one per line as `paise|member`; empty means an equal split. */
@Entity(tableName = "split_expense", indices = [Index("group_id")])
data class SplitExpenseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    @ColumnInfo(name = "group_id") val groupId: Long,
    val title: String,
    val payer: String,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    val on: String,
    val shares: String,
)

/** The single emergency card (id 1). */
@Entity(tableName = "emergency_card")
data class EmergencyCardEntity(
    @PrimaryKey val id: Long = 1,
    val name: String,
    @ColumnInfo(name = "blood_group") val bloodGroup: String,
    val allergies: String,
    val conditions: String,
    val medicines: String,
    val contacts: String,
    val doctor: String,
    val insurance: String,
    val notes: String,
    @ColumnInfo(name = "on_lock_screen") val onLockScreen: Boolean,
)
