package app.assistant.ui.study

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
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
import app.assistant.domain.model.NotificationType
import app.assistant.domain.port.ClassSlot
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.AssistantType
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.DayToggles
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.LifeViewModel
import app.assistant.ui.life.NotifySwitch
import app.assistant.ui.life.NotifyToggle
import app.assistant.ui.life.TimePickDialog
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.format.TextStyle
import java.util.Locale
import javax.inject.Inject

/** The weekly class timetable for college, school or coaching. A record only; nothing is synced. */
@HiltViewModel
class TimetableViewModel @Inject constructor(private val store: StudyStore, private val time: TimeSource, notify: NotifySwitch) :
    LifeViewModel(notify, NotificationType.STUDY) {
    val classes: StateFlow<List<ClassSlot>?> = store.classes().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val todayDay: DayOfWeek get() = time.today().dayOfWeek

    /** Saves the class on every chosen day; an edit keeps its row on its own day. */
    fun save(existing: ClassSlot?, days: Set<DayOfWeek>, start: Int, end: Int, title: String, place: String) {
        if (title.isBlank() || end <= start) return
        replanAfter {
            if (existing != null) {
                store.saveClass(existing.copy(day = days.firstOrNull() ?: existing.day, startMinute = start, endMinute = end, title = title, place = place))
                days.drop(1).forEach { store.saveClass(ClassSlot(0, it, start, end, title, place)) }
            } else {
                days.forEach { store.saveClass(ClassSlot(0, it, start, end, title, place)) }
            }
        }
    }

    fun delete(id: Long) {
        replanAfter { store.deleteClass(id) }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun TimetableScreen(onBack: () -> Unit, viewModel: TimetableViewModel = hiltViewModel()) {
    val classes by viewModel.classes.collectAsStateWithLifecycle()
    val notify by viewModel.notifyOn.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<Long?>(null) } // 0 = new
    val today = viewModel.todayDay
    LazyColumn(
        Modifier.fillMaxSize().consoleGround(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = onBack)
                Caption(stringResource(R.string.timetable_caption), Modifier.padding(start = 14.dp).weight(1f), color = MaterialTheme.colorScheme.primary)
                KeyButton(Icons.Filled.Add, stringResource(R.string.timetable_add), onClick = { editing = 0L }, tint = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            Text(
                stringResource(R.string.timetable_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.enterAnimated(0),
            )
        }
        item { NotifyToggle(notify, stringResource(R.string.timetable_notify), stringResource(R.string.timetable_notify_reason), viewModel::setNotify) }
        val all = classes ?: return@LazyColumn
        if (all.isEmpty()) {
            item {
                Text(stringResource(R.string.timetable_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            item { CredPrimaryButton(stringResource(R.string.timetable_add), onClick = { editing = 0L }) }
            return@LazyColumn
        }
        // Today first, then the rest of the week in order.
        val order = (0 until DAYS).map { today.plus(it.toLong()) }
        order.forEach { d ->
            val list = all.filter { it.day == d }
            if (list.isEmpty()) return@forEach
            item(key = d.name) {
                Column(Modifier.fillMaxWidth().recessedWell(MaterialTheme.shapes.large).padding(12.dp)) {
                    Caption(
                        d.getDisplayName(TextStyle.FULL, Locale.getDefault()).uppercase(Locale.getDefault()) +
                            if (d == today) " · " + stringResource(R.string.timetable_today_short) else "",
                        color = if (d == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        live = d == today,
                    )
                    list.forEachIndexed { i, c ->
                        if (i > 0) HorizontalDivider(color = AssistantColors.Well)
                        Row(Modifier.fillMaxWidth().clickable { editing = c.id }.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                clock(c.startMinute) + "\n" + clock(c.endMinute),
                                style = MaterialTheme.typography.labelMedium.copy(fontFamily = AssistantType.Mono),
                                color = MaterialTheme.colorScheme.secondary,
                                modifier = Modifier.width(TIME_COL),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(c.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground)
                                if (c.place.isNotBlank()) Caption(c.place)
                            }
                        }
                    }
                }
            }
        }
        item {
            Caption(stringResource(R.string.timetable_week_total, hm(all.sumOf { it.endMinute - it.startMinute }), all.size))
        }
    }
    editing?.let { id ->
        val existing = classes.orEmpty().firstOrNull { it.id == id }
        ClassSheet(existing, today, onDismiss = { editing = null }, onSave = viewModel::save, onDelete = {
            viewModel.delete(it)
            editing = null
        })
    }
}

@Composable
private fun ClassSheet(
    existing: ClassSlot?,
    today: DayOfWeek,
    onDismiss: () -> Unit,
    onSave: (ClassSlot?, Set<DayOfWeek>, Int, Int, String, String) -> Unit,
    onDelete: (Long) -> Unit,
) {
    var days by rememberSaveable { mutableStateOf(setOf(existing?.day ?: today)) }
    var start by rememberSaveable { mutableStateOf(existing?.startMinute ?: DEFAULT_START) }
    var end by rememberSaveable { mutableStateOf(existing?.endMinute ?: (DEFAULT_START + DEFAULT_LENGTH)) }
    var title by rememberSaveable { mutableStateOf(existing?.title.orEmpty()) }
    var place by rememberSaveable { mutableStateOf(existing?.place.orEmpty()) }
    var picking by rememberSaveable { mutableStateOf<Int?>(null) } // 0 start, 1 end
    LifeSheet(stringResource(if (existing == null) R.string.timetable_add else R.string.timetable_edit), onDismiss) {
        LifeField(title, { title = it.take(NAME_MAX) }, stringResource(R.string.timetable_subject))
        LifeField(place, { place = it.take(NAME_MAX) }, stringResource(R.string.timetable_place))
        DayToggles(days) { d -> days = if (d in days) days - d else days + d }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            PillButton(
                clock(start),
                onClick = { picking = 0 },
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurface,
            )
            Text("–", color = MaterialTheme.colorScheme.onSurfaceVariant)
            PillButton(
                clock(end),
                onClick = { picking = 1 },
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurface,
            )
        }
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(existing, days, start, end, title.trim(), place.trim())
            onDismiss()
        }, enabled = title.isNotBlank() && days.isNotEmpty() && end > start)
        if (existing != null) TextButton(onClick = { onDelete(existing.id) }) { Text(stringResource(R.string.life_delete)) }
    }
    picking?.let { which ->
        val m = if (which == 0) start else end
        TimePickDialog(LocalTime.of(m / MINUTES_IN_HOUR, m % MINUTES_IN_HOUR), onPick = { t ->
            val v = t.hour * MINUTES_IN_HOUR + t.minute
            if (which == 0) {
                end = (end - start + v).coerceAtMost(LAST_MINUTE)
                start = v
            } else {
                end = v
            }
            picking = null
        }, onDismiss = { picking = null })
    }
}

private const val DAYS = 7
private const val NAME_MAX = 60
private const val DEFAULT_START = 9 * 60
private const val DEFAULT_LENGTH = 60
private const val LAST_MINUTE = 24 * 60 - 1
private val TIME_COL = 64.dp
