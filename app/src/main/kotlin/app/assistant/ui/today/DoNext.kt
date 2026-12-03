package app.assistant.ui.today

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.assistant.R
import app.assistant.domain.engine.assist.NextAction
import app.assistant.domain.engine.assist.NextActionRules
import app.assistant.domain.engine.assist.NextCandidate
import app.assistant.domain.engine.assist.NextReason
import app.assistant.domain.model.MoodEntry
import app.assistant.domain.model.TaskId
import app.assistant.domain.model.TaskStatus
import app.assistant.domain.port.CalendarRepository
import app.assistant.domain.port.ReflectionStore
import app.assistant.domain.port.TaskRepository
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.raisedPanel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import javax.inject.Inject

/** "Do next": one task to do right now and why, chosen by [NextActionRules]. Done and Skip are the User's choice. */
@HiltViewModel
class DoNextViewModel @Inject constructor(
    private val tasks: TaskRepository,
    calendar: CalendarRepository,
    reflection: ReflectionStore,
    private val time: TimeSource,
) : ViewModel() {
    private val skipped = MutableStateFlow<Set<Long>>(emptySet())
    private val today = time.today()

    private val ticker = flow {
        while (true) {
            emit(Unit)
            kotlinx.coroutines.delay(TICK_MS)
        }
    }

    private val mood = runCatching { reflection.moods(today, today) }.getOrDefault(flowOf(emptyList<MoodEntry>()))

    val next: StateFlow<NextAction?> = combine(tasks.openTasks(), calendar.eventsOn(today), mood, skipped, ticker) { open, day, moods, skip, _ ->
        val now = time.now()
        val nextStart = day.timed.mapNotNull { it.timed?.start }.filter { it.isAfter(now) }.minOrNull()
        val free = nextStart?.let { Duration.between(now, it).toMinutes().toInt() }
        val candidates = open.filter { it.status == TaskStatus.OPEN }.map {
            NextCandidate(it.id.value, it.title, it.estimateMinutes, it.priority, it.energy, it.dueDate, it.plannedDate)
        }
        val lowEnergy = moods.lastOrNull()?.let { it.energy <= MoodEntry.ENERGY_RANGE.first } ?: false
        NextActionRules.pick(candidates, time.today(), free, lowEnergy, skip)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    fun done(id: Long) {
        viewModelScope.launch { tasks.markDone(TaskId(id), time.now(), time.today()) }
    }

    fun skip(id: Long) = skipped.update { it + id }

    private companion object {
        const val STOP_MS = 5_000L
        const val TICK_MS = 60_000L
    }
}

@Composable
fun DoNextPanel(viewModel: DoNextViewModel = hiltViewModel()) {
    val next by viewModel.next.collectAsStateWithLifecycle()
    val a = next ?: return
    Column(
        Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Caption(stringResource(R.string.donext_caption), color = MaterialTheme.colorScheme.primary, live = true)
        Text(a.task.title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        Text(reasonText(a), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.donext_done), onClick = { viewModel.done(a.task.id) }, modifier = Modifier.weight(1f))
            PillButton(
                stringResource(R.string.donext_skip),
                onClick = { viewModel.skip(a.task.id) },
                container = MaterialTheme.colorScheme.surfaceVariant,
                content = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun reasonText(a: NextAction): String = when (a.reason) {
    NextReason.OVERDUE -> stringResource(R.string.donext_why_overdue)
    NextReason.DUE_TODAY -> stringResource(R.string.donext_why_due)
    NextReason.QUICK_WIN -> stringResource(R.string.donext_why_quick, a.freeMinutes ?: 0)
    NextReason.FITS_BEFORE_NEXT -> stringResource(R.string.donext_why_fits, a.freeMinutes ?: 0)
    NextReason.TOP_PRIORITY -> stringResource(R.string.donext_why_priority)
}
