package app.assistant.ui.extras

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import app.assistant.domain.engine.tax.SectionUse
import app.assistant.domain.engine.tax.TaxDate
import app.assistant.domain.engine.tax.TaxDateKind
import app.assistant.domain.engine.tax.TaxEntry
import app.assistant.domain.engine.tax.TaxRules
import app.assistant.domain.engine.tax.TaxSection
import app.assistant.domain.format.MoneyFormatter
import app.assistant.domain.model.NotificationType
import app.assistant.domain.model.Paise
import app.assistant.domain.port.PaperStore
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.DatePickDialog
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.LifeViewModel
import app.assistant.ui.life.NotifySwitch
import app.assistant.ui.life.NotifyToggle
import app.assistant.ui.life.OptionKey
import app.assistant.ui.life.toPaise
import app.assistant.ui.study.formatShort
import app.assistant.ui.upkeep.EmptyText
import app.assistant.ui.upkeep.UpkeepFrame
import app.assistant.ui.upkeep.daysText
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

/** Tax helper: deductions recorded per section against the usual caps, and the usual tax dates. A record only. */
@HiltViewModel
class TaxViewModel @Inject constructor(private val store: PaperStore, private val time: TimeSource, notify: NotifySwitch) :
    LifeViewModel(notify, NotificationType.TAX) {
    val entries: StateFlow<List<TaxEntry>?> = store.taxEntries().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val today: LocalDate get() = time.today()

    fun save(e: TaxEntry) = replanAfter { store.saveTax(e) }

    fun delete(id: Long) = replanAfter { store.deleteTax(id) }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun sectionLabel(s: TaxSection): String = stringResource(
    when (s) {
        TaxSection.C80 -> R.string.tax_s_80c
        TaxSection.CCD1B -> R.string.tax_s_80ccd
        TaxSection.D80_SELF -> R.string.tax_s_80d_self
        TaxSection.D80_PARENTS -> R.string.tax_s_80d_parents
        TaxSection.E80 -> R.string.tax_s_80e
        TaxSection.G80 -> R.string.tax_s_80g
        TaxSection.TTA80 -> R.string.tax_s_80tta
        TaxSection.HOME_LOAN_24B -> R.string.tax_s_24b
        TaxSection.OTHER -> R.string.tax_s_other
    },
)

@Composable
fun taxDateLabel(k: TaxDateKind): String = stringResource(
    when (k) {
        TaxDateKind.ADVANCE_1 -> R.string.tax_d_adv1
        TaxDateKind.ADVANCE_2 -> R.string.tax_d_adv2
        TaxDateKind.ADVANCE_3 -> R.string.tax_d_adv3
        TaxDateKind.ADVANCE_4 -> R.string.tax_d_adv4
        TaxDateKind.ITR -> R.string.tax_d_itr
        TaxDateKind.ITR_BELATED -> R.string.tax_d_itr_late
    },
)

@Composable
fun TaxScreen(onBack: () -> Unit, viewModel: TaxViewModel = hiltViewModel()) {
    val list by viewModel.entries.collectAsStateWithLifecycle()
    val notify by viewModel.notifyOn.collectAsStateWithLifecycle()
    val today = viewModel.today
    var fy by rememberSaveable { mutableIntStateOf(TaxRules.fyOf(today)) }
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    val all = list.orEmpty()
    val use = TaxRules.use(all, fy)
    UpkeepFrame(stringResource(R.string.tax_caption), stringResource(R.string.tax_title), onBack, onAdd = { editing = 0L }) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("‹", onClick = { fy -= 1 }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
                Text(
                    stringResource(R.string.tax_fy, fy, (fy + 1) % HUNDRED),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                if (fy < TaxRules.fyOf(today)) {
                    PillButton("›", onClick = { fy += 1 }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReadoutTile(stringResource(R.string.tax_total), MoneyFormatter.format(Paise(TaxRules.totalDeduction(all, fy))), Modifier.weight(1f))
                ReadoutTile(stringResource(R.string.tax_entries), all.count { it.fy == fy }.toString(), Modifier.weight(1f))
            }
        }
        item { Caption(stringResource(R.string.tax_dates)) }
        items(TaxRules.upcoming(today, DATES), key = { "d" + it.kind + it.on }) { DateRow(it, today) }
        item { Note(stringResource(R.string.tax_dates_note)) }
        item { NotifyToggle(notify, stringResource(R.string.tax_notify), stringResource(R.string.tax_notify_reason), viewModel::setNotify) }
        item { Note(stringResource(R.string.tax_regime_note)) }
        items(use.filter { it.used > 0 || it.section.limit != null }.sortedByDescending { it.used }, key = { "s" + it.section }) { SectionRow(it) }
        val mine = all.filter { it.fy == fy }
        item { Caption(stringResource(R.string.tax_paid)) }
        if (list != null && mine.isEmpty()) item { EmptyText(stringResource(R.string.tax_empty)) }
        items(mine, key = { it.id }) { e -> EntryRow(e, onEdit = { editing = e.id }) }
    }
    editing?.let { id ->
        TaxSheet(
            existing = all.firstOrNull { it.id == id },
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
private fun Note(text: String) = Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

@Composable
private fun smallReadout() = app.assistant.ui.designsystem.AssistantType.Readout.copy(
    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
    letterSpacing = MaterialTheme.typography.bodyLarge.letterSpacing,
)

@Composable
private fun SectionRow(u: SectionUse) {
    Column(Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(sectionLabel(u.section), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
        Text(
            u.limit?.let { stringResource(R.string.tax_used_of, MoneyFormatter.format(Paise(u.used)), MoneyFormatter.format(Paise(it))) }
                ?: MoneyFormatter.format(Paise(u.used)),
            style = smallReadout(),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        u.limit?.let { limit ->
            val frac = (u.used.toFloat() / limit).coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(6.dp).recessedWell(CircleShape)) {
                Box(
                    Modifier.fillMaxWidth(frac).fillMaxHeight()
                        .background(if (frac >= 1f) AssistantColors.Good else AssistantColors.Signal, CircleShape),
                )
            }
            u.left?.takeIf { it > 0 }?.let { Caption(stringResource(R.string.tax_left, MoneyFormatter.format(Paise(it)))) }
        }
    }
}

@Composable
private fun DateRow(d: TaxDate, today: LocalDate) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(taxDateLabel(d.kind), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            Caption(
                if (d.percent > 0) {
                    stringResource(R.string.tax_notif_advance, d.percent)
                } else {
                    formatShort(d.on)
                },
            )
        }
        val days = TaxRules.daysLeft(d, today)
        Text(
            daysText(days),
            style = MaterialTheme.typography.titleSmall,
            color = if (days <= WEEK) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EntryRow(e: TaxEntry, onEdit: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(e.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
            Caption(sectionLabel(e.section) + " · " + formatShort(e.on))
        }
        Text(MoneyFormatter.format(e.amount), style = smallReadout(), color = MaterialTheme.colorScheme.onBackground)
        TextButton(onClick = onEdit) { Text(stringResource(R.string.renew_edit)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TaxSheet(existing: TaxEntry?, today: LocalDate, onDismiss: () -> Unit, onSave: (TaxEntry) -> Unit, onDelete: (Long) -> Unit) {
    var section by rememberSaveable { mutableStateOf(existing?.section ?: TaxSection.C80) }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var amount by rememberSaveable { mutableStateOf(existing?.amount?.let { (it.value / HUNDRED).toString() }.orEmpty()) }
    var on by rememberSaveable { mutableStateOf(existing?.on ?: today) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val label = sectionLabel(section)
    LifeSheet(stringResource(if (existing == null) R.string.tax_add else R.string.tax_edit), onDismiss) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            TaxSection.entries.forEach { s -> OptionKey(sectionLabel(s), section == s, { section = s }) }
        }
        LifeField(title, { title = it.take(TITLE_MAX) }, stringResource(R.string.tax_what))
        LifeField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(AMOUNT_MAX) }, stringResource(R.string.renew_amount), number = true)
        Caption(stringResource(R.string.tax_paid_on))
        PillButton(formatShort(on), onClick = {
            picking = true
        }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
        val paise = toPaise(amount)
        CredPrimaryButton(stringResource(R.string.life_save), enabled = paise != null && paise > 0, onClick = {
            onSave(TaxEntry(existing?.id ?: 0, TaxRules.fyOf(on), section, title.ifBlank { label }, Paise(paise ?: 0), on))
            onDismiss()
        })
        if (existing != null) TextButton(onClick = { onDelete(existing.id) }) { Text(stringResource(R.string.life_delete)) }
    }
    if (picking) {
        DatePickDialog(on, onPick = {
            on = it
            picking = false
        }, onDismiss = { picking = false })
    }
}

private const val HUNDRED = 100
private const val DATES = 4
private const val WEEK = 7
private const val TITLE_MAX = 60
private const val AMOUNT_MAX = 12
