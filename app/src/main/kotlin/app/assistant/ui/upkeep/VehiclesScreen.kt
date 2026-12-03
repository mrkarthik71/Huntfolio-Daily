package app.assistant.ui.upkeep

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.assistant.R
import app.assistant.domain.engine.upkeep.Renewal
import app.assistant.domain.engine.upkeep.RenewalKind
import app.assistant.domain.engine.upkeep.RenewalRules
import app.assistant.domain.engine.upkeep.Vehicle
import app.assistant.domain.engine.upkeep.VehicleLog
import app.assistant.domain.engine.upkeep.VehicleLogKind
import app.assistant.domain.engine.upkeep.VehicleRules
import app.assistant.domain.format.MoneyFormatter
import app.assistant.domain.model.NotificationType
import app.assistant.domain.model.Paise
import app.assistant.domain.port.TimeSource
import app.assistant.domain.port.UpkeepStore
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.life.DatePickDialog
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.LifeViewModel
import app.assistant.ui.life.NotifySwitch
import app.assistant.ui.life.NotifyToggle
import app.assistant.ui.life.OptionKey
import app.assistant.ui.life.toPaise
import app.assistant.ui.study.formatShort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** Cars and bikes: service due by date or distance, insurance and PUC, fuel and repair spend. */
@HiltViewModel
class VehiclesViewModel @Inject constructor(private val store: UpkeepStore, private val time: TimeSource, notify: NotifySwitch) :
    LifeViewModel(notify, NotificationType.RENEWAL) {
    val vehicles: StateFlow<List<Vehicle>?> = store.vehicles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)
    val logs: StateFlow<List<VehicleLog>> = store.vehicleLogs().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())
    val renewals: StateFlow<List<Renewal>> = store.renewals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val today: LocalDate get() = time.today()

    /** Saves the vehicle and, when dates are given, its insurance and PUC as renewals linked to it. */
    fun save(v: Vehicle, insuranceOn: LocalDate?, pucOn: LocalDate?, insuranceLabel: String, pucLabel: String) = replanAfter {
        val id = store.saveVehicle(v)
        val linked = renewals.value.filter { it.vehicleId == id }
        listOf(RenewalKind.INSURANCE to insuranceOn, RenewalKind.PUC to pucOn).forEach { (kind, on) ->
            val cur = linked.firstOrNull { it.kind == kind }
            val label = if (kind == RenewalKind.INSURANCE) insuranceLabel else pucLabel
            when {
                on == null -> cur?.let { store.deleteRenewal(it.id) }
                cur == null -> store.saveRenewal(Renewal(0, kind, "$label · ${v.name}", on, null, kind.repeatDays, kind.leadDays, v.regNo, id))
                cur.dueOn != on -> store.saveRenewal(cur.copy(dueOn = on))
            }
        }
    }

    fun delete(id: Long) = replanAfter { store.deleteVehicle(id) }

    fun addLog(l: VehicleLog) = replanAfter { store.saveLog(l) }

    fun deleteLog(id: Long) = replanAfter { store.deleteLog(id) }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun VehiclesScreen(onBack: () -> Unit, onOpenRenewals: () -> Unit, viewModel: VehiclesViewModel = hiltViewModel()) {
    val vehicles by viewModel.vehicles.collectAsStateWithLifecycle()
    val logs by viewModel.logs.collectAsStateWithLifecycle()
    val renewals by viewModel.renewals.collectAsStateWithLifecycle()
    val notify by viewModel.notifyOn.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var logFor by rememberSaveable { mutableStateOf<Long?>(null) }
    val today = viewModel.today
    UpkeepFrame(stringResource(R.string.vehicle_caption), stringResource(R.string.vehicle_title), onBack, onAdd = { editing = 0L }) {
        item { NotifyToggle(notify, stringResource(R.string.vehicle_notify), stringResource(R.string.vehicle_notify_reason), viewModel::setNotify) }
        val all = vehicles ?: return@UpkeepFrame
        if (all.isEmpty()) item { EmptyText(stringResource(R.string.vehicle_empty)) }
        items(all, key = { it.id }) { v ->
            VehicleCard(
                v,
                logs.filter { it.vehicleId == v.id },
                renewals.filter { it.vehicleId == v.id },
                today,
                onEdit = { editing = v.id },
                onLog = { logFor = v.id },
                onDeleteLog = viewModel::deleteLog,
                onOpenRenewals = onOpenRenewals,
            )
        }
    }
    editing?.let { id ->
        val v = vehicles.orEmpty().firstOrNull { it.id == id }
        VehicleSheet(v, renewals.filter { it.vehicleId == id && v != null }, today, onDismiss = { editing = null }, onSave = viewModel::save, onDelete = {
            viewModel.delete(it)
            editing = null
        })
    }
    logFor?.let { id -> LogSheet(id, today, onDismiss = { logFor = null }, onSave = viewModel::addLog) }
}

@Composable
private fun VehicleCard(
    v: Vehicle,
    logs: List<VehicleLog>,
    renewals: List<Renewal>,
    today: LocalDate,
    onEdit: () -> Unit,
    onLog: () -> Unit,
    onDeleteLog: (Long) -> Unit,
    onOpenRenewals: () -> Unit,
) {
    val due = VehicleRules.nextService(v, logs, today)
    val monthStart = today.withDayOfMonth(1)
    val fuel = VehicleRules.spent(logs, v.id, monthStart, today, VehicleLogKind.FUEL)
    val all = VehicleRules.spent(logs, v.id, today.minusYears(1), today)
    Column(Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(v.name, style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onBackground)
                if (v.regNo.isNotBlank()) Caption(v.regNo)
            }
            TextButton(onClick = onEdit) { Text(stringResource(R.string.renew_edit)) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            val serviceDays = due.due?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it).toInt() }
            ReadoutTile(
                stringResource(R.string.vehicle_service),
                due.due?.let { formatShort(it) } ?: "—",
                Modifier.weight(1f),
                note = serviceDays?.let { daysText(it) } ?: stringResource(R.string.vehicle_service_unknown),
                noteColor = if ((serviceDays ?: Int.MAX_VALUE) <= SOON_DAYS) AssistantColors.Signal else MaterialTheme.colorScheme.secondary,
            )
            ReadoutTile(
                stringResource(R.string.vehicle_odometer),
                due.currentKm?.let { stringResource(R.string.vehicle_km, it) } ?: "—",
                Modifier.weight(1f),
                note = due.dueKm?.let { stringResource(R.string.vehicle_due_at_km, it) },
            )
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ReadoutTile(stringResource(R.string.vehicle_fuel_month), MoneyFormatter.format(Paise(fuel)), Modifier.weight(1f))
            ReadoutTile(stringResource(R.string.vehicle_spent_year), MoneyFormatter.format(Paise(all)), Modifier.weight(1f))
        }
        renewals.forEach { r ->
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    kindLabel(r.kind),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    formatShort(r.dueOn) + " · " + daysText(RenewalRules.daysLeft(r, today)),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (renewals.isNotEmpty()) TextButton(onClick = onOpenRenewals) { Text(stringResource(R.string.renew_title)) }
        PillButton(stringResource(R.string.vehicle_add_log), onClick = onLog)
        logs.take(RECENT).forEach { l ->
            HorizontalDivider(color = AssistantColors.Well)
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(logKindLabel(l.kind) + (l.note.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""), style = MaterialTheme.typography.bodyMedium)
                    Caption(
                        listOfNotNull(formatShort(l.on), l.odometerKm?.let { stringResource(R.string.vehicle_km, it) }).joinToString(" · "),
                    )
                }
                l.amount?.let { Text(MoneyFormatter.format(it), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary) }
                TextButton(onClick = { onDeleteLog(l.id) }) { Text(stringResource(R.string.life_delete)) }
            }
        }
    }
}

@Composable
private fun logKindLabel(k: VehicleLogKind): String = stringResource(
    when (k) {
        VehicleLogKind.SERVICE -> R.string.vehicle_log_service
        VehicleLogKind.FUEL -> R.string.vehicle_log_fuel
        VehicleLogKind.REPAIR -> R.string.vehicle_log_repair
        VehicleLogKind.OTHER -> R.string.vehicle_log_other
    },
)

@Composable
private fun VehicleSheet(
    existing: Vehicle?,
    linked: List<Renewal>,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (Vehicle, LocalDate?, LocalDate?, String, String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(existing?.name.orEmpty()) }
    var bike by rememberSaveable { mutableStateOf(existing?.bike ?: false) }
    var reg by rememberSaveable { mutableStateOf(existing?.regNo.orEmpty()) }
    var everyKm by rememberSaveable { mutableStateOf((existing?.serviceEveryKm ?: DEFAULT_KM_CAR).toString()) }
    var everyMonths by rememberSaveable { mutableStateOf((existing?.serviceEveryMonths ?: DEFAULT_MONTHS).toString()) }
    var lastOn by rememberSaveable { mutableStateOf(existing?.lastServiceOn) }
    var lastKm by rememberSaveable { mutableStateOf(existing?.lastServiceKm?.toString().orEmpty()) }
    var insurance by rememberSaveable { mutableStateOf(linked.firstOrNull { it.kind == RenewalKind.INSURANCE }?.dueOn) }
    var puc by rememberSaveable { mutableStateOf(linked.firstOrNull { it.kind == RenewalKind.PUC }?.dueOn) }
    var picking by rememberSaveable { mutableStateOf<Int?>(null) } // 0 last service, 1 insurance, 2 PUC
    val insLabel = kindLabel(RenewalKind.INSURANCE)
    val pucLabel = kindLabel(RenewalKind.PUC)
    LifeSheet(stringResource(if (existing == null) R.string.vehicle_add else R.string.vehicle_edit), onDismiss) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OptionKey(stringResource(R.string.vehicle_car), !bike, {
                bike = false
                if (existing == null) everyKm = DEFAULT_KM_CAR.toString()
            })
            OptionKey(stringResource(R.string.vehicle_bike), bike, {
                bike = true
                if (existing == null) everyKm = DEFAULT_KM_BIKE.toString()
            })
        }
        LifeField(name, { name = it.take(NAME_MAX) }, stringResource(R.string.vehicle_name))
        LifeField(reg, { reg = it.uppercase().take(REG_MAX) }, stringResource(R.string.vehicle_reg))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            LifeField(everyKm, {
                everyKm = it.filter(Char::isDigit).take(DIGITS)
            }, stringResource(R.string.vehicle_every_km), Modifier.weight(1f), number = true)
            LifeField(everyMonths, {
                everyMonths = it.filter(Char::isDigit).take(2)
            }, stringResource(R.string.vehicle_every_months), Modifier.weight(1f), number = true)
        }
        Caption(stringResource(R.string.vehicle_last_service))
        Row(
            Modifier.horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DateKey(lastOn, stringResource(R.string.vehicle_pick_date)) { picking = 0 }
        }
        LifeField(lastKm, { lastKm = it.filter(Char::isDigit).take(DIGITS) }, stringResource(R.string.vehicle_last_km), number = true)
        Caption(insLabel)
        DateKey(insurance, stringResource(R.string.vehicle_pick_date)) { picking = 1 }
        Caption(pucLabel)
        DateKey(puc, stringResource(R.string.vehicle_pick_date)) { picking = 2 }
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(
                Vehicle(
                    existing?.id ?: 0,
                    name.trim(),
                    bike,
                    reg.trim(),
                    everyKm.toIntOrNull() ?: 0,
                    everyMonths.toIntOrNull() ?: 0,
                    lastOn,
                    lastKm.toIntOrNull(),
                ),
                insurance,
                puc,
                insLabel,
                pucLabel,
            )
            onDismiss()
        }, enabled = name.isNotBlank())
        if (existing != null) TextButton(onClick = { onDelete(existing.id) }) { Text(stringResource(R.string.life_delete)) }
    }
    picking?.let { which ->
        val initial = when (which) {
            0 -> lastOn
            1 -> insurance
            else -> puc
        } ?: today
        DatePickDialog(initial, onPick = { d ->
            when (which) {
                0 -> lastOn = d
                1 -> insurance = d
                else -> puc = d
            }
            picking = null
        }, onDismiss = { picking = null })
    }
}

@Composable
private fun DateKey(date: LocalDate?, empty: String, onClick: () -> Unit) {
    PillButton(
        date?.let {
            formatShort(it)
        } ?: empty,
        onClick = onClick,
        container = MaterialTheme.colorScheme.surfaceVariant,
        content = MaterialTheme.colorScheme.onSurface,
    )
}

@Composable
private fun LogSheet(vehicleId: Long, today: LocalDate, onDismiss: () -> Unit, onSave: (VehicleLog) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(VehicleLogKind.FUEL) }
    var km by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var note by rememberSaveable { mutableStateOf("") }
    var on by rememberSaveable { mutableStateOf(today) }
    var picking by rememberSaveable { mutableStateOf(false) }
    LifeSheet(stringResource(R.string.vehicle_add_log), onDismiss) {
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            VehicleLogKind.entries.forEach { k -> OptionKey(logKindLabel(k), kind == k, { kind = k }) }
        }
        DateKey(on, "") { picking = true }
        LifeField(km, { km = it.filter(Char::isDigit).take(DIGITS) }, stringResource(R.string.vehicle_odometer_now), number = true)
        LifeField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(AMOUNT_MAX) }, stringResource(R.string.renew_amount), number = true)
        LifeField(note, { note = it.take(NAME_MAX) }, stringResource(R.string.renew_note))
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(VehicleLog(0, vehicleId, on, kind, km.toIntOrNull(), toPaise(amount)?.let(::Paise), note.trim()))
            onDismiss()
        }, enabled = km.isNotBlank() || toPaise(amount) != null)
    }
    if (picking) {
        DatePickDialog(on, onPick = {
            on = it
            picking = false
        }, onDismiss = { picking = false })
    }
}

private const val RECENT = 5
private const val SOON_DAYS = 14
private const val DEFAULT_KM_CAR = 10_000
private const val DEFAULT_KM_BIKE = 3_000
private const val DEFAULT_MONTHS = 12
private const val NAME_MAX = 40
private const val REG_MAX = 14
private const val DIGITS = 7
private const val AMOUNT_MAX = 12
