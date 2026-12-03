package app.assistant.ui.upkeep

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.assistant.R
import app.assistant.domain.port.EmergencyCard
import app.assistant.domain.port.UpkeepStore
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.NotifyToggle
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The emergency card. Nothing is sent anywhere; it is only shown. */
@HiltViewModel
class EmergencyViewModel @Inject constructor(private val store: UpkeepStore) : ViewModel() {
    val card: StateFlow<EmergencyCard?> = store.emergency().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    fun save(c: EmergencyCard) {
        viewModelScope.launch { store.saveEmergency(c) }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/**
 * Used by the lock screen: exposes the card only when the User chose to show it there. This is the
 * one piece of user data the lock screen may show, and only by the User's explicit choice.
 */
@HiltViewModel
class EmergencyLockViewModel @Inject constructor(store: UpkeepStore) : ViewModel() {
    val card: StateFlow<EmergencyCard?> = store.emergency()
        .map { c -> c.takeIf { it.onLockScreen && !it.isEmpty } }
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun EmergencyScreen(onBack: () -> Unit, viewModel: EmergencyViewModel = hiltViewModel()) {
    val saved by viewModel.card.collectAsStateWithLifecycle()
    val c = saved ?: return
    var editing by rememberSaveable { mutableStateOf(false) }
    UpkeepFrame(stringResource(R.string.sos_caption), stringResource(R.string.sos_title), onBack, onAdd = null) {
        if (!editing && !c.isEmpty) {
            item { EmergencyCardView(c) }
            item { TextButton(onClick = { editing = true }) { Text(stringResource(R.string.renew_edit)) } }
        } else {
            item {
                EmergencyForm(c, onSave = {
                    viewModel.save(it)
                    editing = false
                })
            }
        }
    }
}

@Composable
private fun EmergencyForm(c: EmergencyCard, onSave: (EmergencyCard) -> Unit) {
    var name by rememberSaveable { mutableStateOf(c.name) }
    var blood by rememberSaveable { mutableStateOf(c.bloodGroup) }
    var allergies by rememberSaveable { mutableStateOf(c.allergies) }
    var conditions by rememberSaveable { mutableStateOf(c.conditions) }
    var medicines by rememberSaveable { mutableStateOf(c.medicines) }
    var contacts by rememberSaveable { mutableStateOf(c.contacts) }
    var doctor by rememberSaveable { mutableStateOf(c.doctor) }
    var insurance by rememberSaveable { mutableStateOf(c.insurance) }
    var notes by rememberSaveable { mutableStateOf(c.notes) }
    var onLock by rememberSaveable { mutableStateOf(c.onLockScreen) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LifeField(name, { name = it.take(SHORT) }, stringResource(R.string.sos_name))
        LifeField(blood, { blood = it.take(BLOOD) }, stringResource(R.string.sos_blood))
        LifeField(allergies, { allergies = it.take(LONG) }, stringResource(R.string.sos_allergies))
        LifeField(conditions, { conditions = it.take(LONG) }, stringResource(R.string.sos_conditions))
        LifeField(medicines, { medicines = it.take(LONG) }, stringResource(R.string.sos_medicines))
        LifeField(contacts, { contacts = it.take(LONG) }, stringResource(R.string.sos_contacts))
        LifeField(doctor, { doctor = it.take(SHORT) }, stringResource(R.string.sos_doctor))
        LifeField(insurance, { insurance = it.take(SHORT) }, stringResource(R.string.sos_insurance))
        LifeField(notes, { notes = it.take(LONG) }, stringResource(R.string.sos_notes))
        NotifyToggle(onLock, stringResource(R.string.sos_on_lock), stringResource(R.string.sos_on_lock_why), { onLock = it })
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(EmergencyCard(name, blood, allergies, conditions, medicines, contacts, doctor, insurance, notes, onLock))
        })
    }
}

/** Large, plain text so someone helping can read it fast. */
@Composable
fun EmergencyCardView(c: EmergencyCard, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (c.name.isNotBlank()) Text(c.name, style = MaterialTheme.typography.headlineSmall, color = MaterialTheme.colorScheme.onBackground)
        if (c.bloodGroup.isNotBlank()) Line(stringResource(R.string.sos_blood), c.bloodGroup, big = true)
        Line(stringResource(R.string.sos_allergies), c.allergies, alert = true)
        Line(stringResource(R.string.sos_conditions), c.conditions)
        Line(stringResource(R.string.sos_medicines), c.medicines)
        Line(stringResource(R.string.sos_contacts), c.contacts)
        Line(stringResource(R.string.sos_doctor), c.doctor)
        Line(stringResource(R.string.sos_insurance), c.insurance)
        Line(stringResource(R.string.sos_notes), c.notes)
    }
}

@Composable
private fun Line(label: String, value: String, big: Boolean = false, alert: Boolean = false) {
    if (value.isBlank()) return
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Caption(label, color = if (alert) AssistantColors.Signal else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(
            value,
            style = if (big) MaterialTheme.typography.displaySmall else MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
        )
    }
}

/** The lock screen's "Emergency info" button and its dialog; nothing shows unless the User turned it on. */
@Composable
fun EmergencyOnLock(viewModel: EmergencyLockViewModel = hiltViewModel()) {
    val c by viewModel.card.collectAsStateWithLifecycle()
    val card = c ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    TextButton(onClick = { open = true }) { Text(stringResource(R.string.sos_lock_button), color = AssistantColors.Signal) }
    if (open) {
        AlertDialog(
            onDismissRequest = { open = false },
            containerColor = AssistantColors.PanelTop,
            confirmButton = { TextButton(onClick = { open = false }) { Text(stringResource(R.string.life_ok)) } },
            title = { Text(stringResource(R.string.sos_title)) },
            text = { Column(Modifier.verticalScroll(rememberScrollState())) { EmergencyCardView(card) } },
        )
    }
}

private const val SHORT = 80
private const val BLOOD = 8
private const val LONG = 600
