package app.assistant.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "tax_entry")
data class TaxEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fy: Int,
    val section: String,
    val title: String,
    @ColumnInfo(name = "amount_paise") val amountPaise: Long,
    @ColumnInfo(name = "paid_on") val paidOn: String,
)

@Entity(tableName = "read_item")
data class ReadItemEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val title: String,
    @ColumnInfo(name = "added_on") val addedOn: String,
    @ColumnInfo(name = "read_on") val readOn: String?,
    val note: String,
)
