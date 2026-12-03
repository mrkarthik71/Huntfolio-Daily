package app.assistant.ui.upkeep

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.assistant.R
import app.assistant.domain.engine.split.SplitExpense
import app.assistant.domain.engine.split.SplitGroup
import app.assistant.domain.engine.split.SplitRules
import app.assistant.domain.engine.split.Transfer
import app.assistant.domain.format.MoneyFormatter
import app.assistant.domain.model.Paise
import app.assistant.domain.port.PersonalStore
import app.assistant.domain.port.TimeSource
import app.assistant.domain.port.UpkeepStore
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.OptionKey
import app.assistant.ui.life.toPaise
import app.assistant.ui.study.formatShort
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Shared expenses for a trip, a flat or a dinner: who paid, who owes, and the fewest payments to settle. Nothing is paid from here. */
@HiltViewModel
class SplitViewModel @Inject constructor(private val store: UpkeepStore, private val personal: PersonalStore, private val time: TimeSource) : ViewModel() {
    val groups: StateFlow<List<SplitGroup>?> = store.groups().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)
    val expenses: StateFlow<List<SplitExpense>> = store.expenses().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    fun newGroup(name: String, others: List<String>) {
        viewModelScope.launch { store.saveGroup(SplitGroup(0, name, listOf(SplitRules.ME) + others, time.today(), closed = false)) }
    }

    fun addExpense(groupId: Long, title: String, payer: String, paise: Long, among: List<String>, all: List<String>) {
        viewModelScope.launch {
            val shares = if (among.size ==
                all.size
            ) {
                emptyMap()
            } else {
                SplitRules.sharesOf(SplitExpense(0, groupId, title, payer, Paise(paise), time.today()), among)
            }
            store.saveExpense(SplitExpense(0, groupId, title, payer, Paise(paise), time.today(), shares))
        }
    }

    fun deleteExpense(id: Long) {
        viewModelScope.launch { store.deleteExpense(id) }
    }

    /** Copies the User's settle-up payments into Money owed, then closes the group. */
    fun moveToOwed(group: SplitGroup, transfers: List<Transfer>, note: String) {
        viewModelScope.launch {
            transfers.filter { it.from == SplitRules.ME || it.to == SplitRules.ME }.forEach { t ->
                val theyOwe = t.to == SplitRules.ME
                personal.addIou(if (theyOwe) t.from else t.to, Paise(t.paise), theyOwe, note, time.today())
            }
            store.saveGroup(group.copy(closed = true))
        }
    }

    fun delete(id: Long) {
        viewModelScope.launch { store.deleteGroup(id) }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
private fun who(name: String): String = if (name == SplitRules.ME) stringResource(R.string.split_you) else name

@Composable
fun SplitScreen(onBack: () -> Unit, viewModel: SplitViewModel = hiltViewModel()) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val expenses by viewModel.expenses.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<Long?>(null) }
    var adding by rememberSaveable { mutableStateOf(false) }
    val group = groups.orEmpty().firstOrNull { it.id == open }
    if (group != null) {
        GroupScreen(group, expenses.filter { it.groupId == group.id }, onBack = { open = null }, viewModel)
        return
    }
    UpkeepFrame(stringResource(R.string.split_caption), stringResource(R.string.split_title), onBack, onAdd = { adding = true }) {
        val all = groups ?: return@UpkeepFrame
        if (all.isEmpty()) item { EmptyText(stringResource(R.string.split_empty)) }
        items(all, key = { it.id }) { g ->
            val mine = SplitRules.balances(g, expenses)[SplitRules.ME] ?: 0
            Row(
                Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).clickable { open = g.id }.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(g.name, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
                    Caption(
                        stringResource(R.string.split_people, g.members.size) + " · " + MoneyFormatter.format(Paise(SplitRules.total(g, expenses))) +
                            if (g.closed) " · " + stringResource(R.string.split_closed) else "",
                    )
                }
                BalanceText(mine)
            }
        }
    }
    if (adding) NewGroupSheet(onDismiss = { adding = false }, onSave = viewModel::newGroup)
}

@Composable
private fun BalanceText(mine: Long) {
    val text = when {
        mine > 0 -> stringResource(R.string.split_you_get, MoneyFormatter.format(Paise(mine)))
        mine < 0 -> stringResource(R.string.split_you_owe, MoneyFormatter.format(Paise(-mine)))
        else -> stringResource(R.string.split_square)
    }
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        color = if (mine >
            0
        ) {
            AssistantColors.Good
        } else if (mine < 0) {
            AssistantColors.Signal
        } else {
            MaterialTheme.colorScheme.onSurfaceVariant
        },
    )
}

@Composable
private fun GroupScreen(group: SplitGroup, expenses: List<SplitExpense>, onBack: () -> Unit, viewModel: SplitViewModel) {
    var adding by rememberSaveable { mutableStateOf(false) }
    val balances = SplitRules.balances(group, expenses)
    val transfers = SplitRules.settle(balances)
    val note = stringResource(R.string.split_owed_note, group.name)
    UpkeepFrame(stringResource(R.string.split_caption), group.name, onBack, onAdd = if (group.closed) null else ({ adding = true })) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ReadoutTile(stringResource(R.string.split_total), MoneyFormatter.format(Paise(SplitRules.total(group, expenses))), Modifier.weight(1f))
                ReadoutTile(stringResource(R.string.split_my_share), MoneyFormatter.format(Paise(SplitRules.myShare(group, expenses))), Modifier.weight(1f))
            }
        }
        item {
            Column(Modifier.fillMaxWidth().recessedWell(MaterialTheme.shapes.large).padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Caption(stringResource(R.string.split_settle))
                if (transfers.isEmpty()) Text(stringResource(R.string.split_square), style = MaterialTheme.typography.bodyMedium)
                transfers.forEach { t ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.split_pays, who(t.from), who(t.to)),
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                        )
                        Text(MoneyFormatter.format(Paise(t.paise)), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.secondary)
                    }
                }
                if (!group.closed && transfers.any { it.from == SplitRules.ME || it.to == SplitRules.ME }) {
                    PillButton(stringResource(R.string.split_to_owed), onClick = { viewModel.moveToOwed(group, transfers, note) })
                }
            }
        }
        if (expenses.isEmpty()) item { EmptyText(stringResource(R.string.split_no_expenses)) }
        items(expenses, key = { it.id }) { e ->
            Column {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(e.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                        Caption(stringResource(R.string.split_paid_by, who(e.payer)) + " · " + formatShort(e.on))
                    }
                    Text(MoneyFormatter.format(e.amount), style = MaterialTheme.typography.titleSmall)
                    if (!group.closed) TextButton(onClick = { viewModel.deleteExpense(e.id) }) { Text(stringResource(R.string.life_delete)) }
                }
                HorizontalDivider(color = AssistantColors.Well)
            }
        }
        item {
            TextButton(onClick = {
                viewModel.delete(group.id)
                onBack()
            }) { Text(stringResource(R.string.split_delete_group)) }
        }
    }
    if (adding) {
        ExpenseSheet(group, onDismiss = {
            adding = false
        }, onSave = { title, payer, paise, among -> viewModel.addExpense(group.id, title, payer, paise, among, group.members) })
    }
}

@Composable
private fun NewGroupSheet(onDismiss: () -> Unit, onSave: (String, List<String>) -> Unit) {
    var name by rememberSaveable { mutableStateOf("") }
    var people by rememberSaveable { mutableStateOf("") }
    val others = people.split(',', '\n').map { it.trim().removePrefix("@") }.filter { it.isNotBlank() }
    LifeSheet(stringResource(R.string.split_new), onDismiss) {
        LifeField(name, { name = it.take(NAME_MAX) }, stringResource(R.string.split_group_name))
        LifeField(people, { people = it.take(PEOPLE_MAX) }, stringResource(R.string.split_members))
        Caption(stringResource(R.string.split_members_hint))
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(name.trim(), others)
            onDismiss()
        }, enabled = name.isNotBlank() && others.isNotEmpty())
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ExpenseSheet(group: SplitGroup, onDismiss: () -> Unit, onSave: (String, String, Long, List<String>) -> Unit) {
    var title by rememberSaveable { mutableStateOf("") }
    var amount by rememberSaveable { mutableStateOf("") }
    var payer by rememberSaveable { mutableStateOf(SplitRules.ME) }
    var among by rememberSaveable { mutableStateOf(group.members) }
    LifeSheet(stringResource(R.string.split_add_expense), onDismiss) {
        LifeField(title, { title = it.take(NAME_MAX) }, stringResource(R.string.split_what))
        LifeField(amount, { amount = it.filter { c -> c.isDigit() || c == '.' }.take(AMOUNT_MAX) }, stringResource(R.string.renew_amount), number = true)
        Caption(stringResource(R.string.split_who_paid))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            group.members.forEach { m -> OptionKey(who(m), payer == m, { payer = m }) }
        }
        Caption(stringResource(R.string.split_split_between))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            group.members.forEach { m -> OptionKey(who(m), m in among, { among = if (m in among) among - m else among + m }) }
        }
        val paise = toPaise(amount)
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(title.trim(), payer, paise ?: 0, group.members.filter { it in among })
            onDismiss()
        }, enabled = title.isNotBlank() && paise != null && among.isNotEmpty())
    }
}

private const val NAME_MAX = 40
private const val PEOPLE_MAX = 400
private const val AMOUNT_MAX = 12
