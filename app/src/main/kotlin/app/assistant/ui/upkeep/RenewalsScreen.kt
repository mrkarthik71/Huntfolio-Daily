package app.assistant.ui.upkeep

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.assistant.domain.engine.upkeep.FoundRenewal
import app.assistant.domain.engine.upkeep.RechargeText
import app.assistant.domain.engine.upkeep.Renewal
import app.assistant.domain.engine.upkeep.RenewalKind
import app.assistant.domain.engine.upkeep.RenewalRules
import app.assistant.domain.format.MoneyFormatter
import app.assistant.domain.model.NotificationType
import app.assistant.domain.model.Paise
import app.assistant.domain.port.TimeSource
import app.assistant.domain.port.UpkeepStore
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.PillButton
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

/** Recharges, DTH, FASTag, policies, PUC and documents with a renewal date. A record only; nothing is paid. */
@HiltViewModel
class RenewalsViewModel @Inject constructor(private val store: UpkeepStore, private val time: TimeSource, notify: NotifySwitch) :
    LifeViewModel(notify, NotificationType.RENEWAL) {
    val renewals: StateFlow<List<Renewal>?> = store.renewals().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val today: LocalDate get() = time.today()

    fun save(r: Renewal) = replanAfter { store.saveRenewal(r) }

    fun renewed(r: Renewal) = replanAfter { RenewalRules.renewed(r, time.today())?.let { store.saveRenewal(it) } }

    fun delete(id: Long) = replanAfter { store.deleteRenewal(id) }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun kindLabel(k: RenewalKind): String = stringResource(
    when (k) {
        RenewalKind.MOBILE -> R.string.renew_k_mobile
        RenewalKind.DTH -> R.string.renew_k_dth
        RenewalKind.FASTAG -> R.string.renew_k_fastag
        RenewalKind.BROADBAND -> R.string.renew_k_broadband
        RenewalKind.INSURANCE -> R.string.renew_k_insurance
        RenewalKind.PUC -> R.string.renew_k_puc
        RenewalKind.LICENCE -> R.string.renew_k_licence
        RenewalKind.PASSPORT -> R.string.renew_k_passport
        RenewalKind.OTHER -> R.string.renew_k_other
    },
)

@Composable
fun RenewalsScreen(onBack: () -> Unit, initialText: String = "", viewModel: RenewalsViewModel = hiltViewModel()) {
    val list by viewModel.renewals.collectAsStateWithLifecycle()
    val notify by viewModel.notifyOn.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Long?>(if (initialText.isNotBlank()) 0L else null) }
    val today = viewModel.today
    UpkeepFrame(stringResource(R.string.renew_caption), stringResource(R.string.renew_title), onBack, onAdd = { editing = 0L }) {
        item { NotifyToggle(notify, stringResource(R.string.renew_notify), stringResource(R.string.renew_notify_reason), viewModel::setNotify) }
        val all = list ?: return@UpkeepFrame
        if (all.isEmpty()) item { EmptyText(stringResource(R.string.renew_empty)) }
        items(all, key = { it.id }) { r -> RenewalRow(r, today, onEdit = { editing = r.id }, onRenewed = { viewModel.renewed(r) }) }
    }
    editing?.let { id ->
        RenewalSheet(
            existing = list.orEmpty().firstOrNull { it.id == id },
            initialText = if (id == 0L) initialText else "",
            today = today,
            onDismiss = { editing = null },
            onSave = viewModel::save,
            onDelete = {
                viewModel.delete(it)
                editing = null
            },
        )
    }
}

@Composable
private fun RenewalRow(r: Renewal, today: LocalDate, onEdit: () -> Unit, onRenewed: () -> Unit) {
    val days = RenewalRules.daysLeft(r, today)
    val soon = days <= r.leadDays
    Column(
        Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Caption(kindLabel(r.kind))
                Text(r.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    daysText(days),
                    style = MaterialTheme.typography.titleSmall,
                    color = if (days <
                        0
                    ) {
                        AssistantColors.Signal
                    } else if (soon) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurfaceVariant
                    },
                )
                Caption(formatShort(r.dueOn))
            }
        }
        val details = listOfNotNull(r.amount?.let { MoneyFormatter.format(it) }, r.note.ifBlank { null }).joinToString(" · ")
        if (details.isNotEmpty()) Text(details, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (r.repeatDays != null && soon) PillButton(stringResource(R.string.renew_done), onClick = onRenewed)
            TextButton(onClick = onEdit) { Text(stringResource(R.string.renew_edit)) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RenewalSheet(
    existing: Renewal?,
    initialText: String,
    today: LocalDate,
    onDismiss: () -> Unit,
    onSave: (Renewal) -> Unit,
    onDelete: (Long) -> Unit,
) {
    val found = remember(initialText) { RechargeText.find(initialText, today) }
    var kind by rememberSaveable { mutableStateOf(existing?.kind ?: found?.kind ?: RenewalKind.MOBILE) }
    var title by rememberSaveable { mutableStateOf(existing?.title ?: found?.provider.orEmpty()) }
    var due by rememberSaveable { mutableStateOf(existing?.dueOn ?: found?.expiresOn ?: today.plusDays(kind.repeatDays?.toLong() ?: DEFAULT_DAYS)) }
    var amount by rememberSaveable { mutableStateOf(existing?.amount?.let { (it.value / HUNDRED).toString() }.orEmpty()) }
    var repeat by rememberSaveable { mutableStateOf(existing?.repeatDays ?: kind.repeatDays) }
    var note by rememberSaveable { mutableStateOf(existing?.note.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val kindName = kindLabel(kind)
    LifeSheet(stringResource(if (existing == null) R.string.renew_add else R.string.renew_edit), onDismiss) {
        if (existing == null) {
            PasteMessage(today) { f ->
                kind = f.kind
                due = f.expiresOn
                repeat = f.kind.repeatDays
                if (title.isBlank()) title = f.provider.orEmpty()
            }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            RenewalKind.entries.forEach { k ->
                OptionKey(kindLabel(k), kind == k, {
                    kind = k
                    repeat = k.repeatDays
                })
            }
        }
        LifeField(title, { title = it.take(TITLE_MAX) }, stringResource(R.string.renew_name))
        Caption(stringResource(R.string.renew_due))
        PillButton(formatShort(due), onClick = {
            picking = true
        }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
        Caption(stringResource(R.string.renew_repeat))
        RepeatKeys(repeat) { repeat = it }
        LifeField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(AMOUNT_MAX) }, stringResource(R.string.renew_amount), number = true)
        LifeField(note, { note = it.take(NOTE_MAX) }, stringResource(R.string.renew_note))
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(
                Renewal(
                    existing?.id ?: 0,
                    kind,
                    title.ifBlank { kindName },
                    due,
                    toPaise(amount)?.let(::Paise),
                    repeat,
                    existing?.leadDays ?: kind.leadDays,
                    note,
                    existing?.vehicleId,
                ),
            )
            onDismiss()
        })
        if (existing != null) TextButton(onClick = { onDelete(existing.id) }) { Text(stringResource(R.string.life_delete)) }
    }
    if (picking) {
        DatePickDialog(due, onPick = {
            due = it
            picking = false
        }, onDismiss = { picking = false })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RepeatKeys(repeat: Int?, onPick: (Int?) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        REPEATS.forEach { d ->
            OptionKey(if (d == null) stringResource(R.string.renew_once) else stringResource(R.string.renew_every_days, d), repeat == d, { onPick(d) })
        }
    }
}

/** A field to paste a recharge message into; the text is read by rules and then dropped. */
@Composable
private fun PasteMessage(today: LocalDate, onFound: (FoundRenewal) -> Unit) {
    var message by rememberSaveable { mutableStateOf("") }
    var notFound by rememberSaveable { mutableStateOf(false) }
    LifeField(message, { message = it.take(MESSAGE_MAX) }, stringResource(R.string.renew_paste))
    if (message.isNotBlank()) {
        PillButton(stringResource(R.string.renew_read), onClick = {
            val f = RechargeText.find(message, today)
            notFound = f == null
            if (f != null) {
                onFound(f)
                message = ""
            }
        })
    }
    if (notFound) Caption(stringResource(R.string.renew_not_found), color = AssistantColors.Signal)
}

private val REPEATS = listOf(null, 28, 30, 56, 84, 90, 180, 365)
private const val DEFAULT_DAYS = 30L
private const val HUNDRED = 100
private const val MESSAGE_MAX = 1_000
private const val TITLE_MAX = 60
private const val NOTE_MAX = 120
private const val AMOUNT_MAX = 12
