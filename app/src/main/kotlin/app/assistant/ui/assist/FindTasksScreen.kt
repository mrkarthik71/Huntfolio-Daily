package app.assistant.ui.assist

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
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
import app.assistant.domain.engine.assist.FoundWhen
import app.assistant.domain.engine.assist.TaskFinder
import app.assistant.domain.engine.tasks.TaskInput
import app.assistant.domain.error.Outcome
import app.assistant.domain.port.AdviceItem
import app.assistant.domain.port.Advisor
import app.assistant.domain.port.ExtractAdvice
import app.assistant.domain.port.ReviewFacts
import app.assistant.domain.port.TaskRepository
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.life.OptionKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.util.Locale
import javax.inject.Inject

/** One row the User can tick: a found to-do and the day it would go on. */
data class FoundRow(val title: String, val whenHint: FoundWhen, val on: LocalDate?, val keep: Boolean = true)

data class FindUi(val rows: List<FoundRow> = emptyList(), val byAi: Boolean = false, val thinking: Boolean = false, val added: Int? = null)

/**
 * Finds to-dos in a message or note. The rules answer at once; when on-device (or Cloud) AI is on,
 * its validated answer replaces them. Nothing is added until the User taps Add (CLAUDE.md:
 * changes only after the User accepts).
 */
@HiltViewModel
class FindTasksViewModel @Inject constructor(private val advisor: Advisor, private val tasks: TaskRepository, private val time: TimeSource) : ViewModel() {
    private val _ui = MutableStateFlow(FindUi())
    val ui: StateFlow<FindUi> = _ui.asStateFlow()
    private var aiJob: Job? = null

    fun find(text: String) {
        val today = time.today()
        val rules = TaskFinder.find(text, today).map { FoundRow(it.title, it.whenHint, it.on) }
        _ui.value = FindUi(rules, byAi = false, thinking = text.isNotBlank() && text.length <= AI_MAX_CHARS)
        aiJob?.cancel()
        if (text.isBlank() || text.length > AI_MAX_CHARS) return
        aiJob = viewModelScope.launch {
            val advice = runCatching { advisor.findTasks(ReviewFacts(items = listOf(AdviceItem("x1", text)), summaryLine = "x1")) }.getOrNull()
            val ai = (advice as? ExtractAdvice.Tasks)?.tasks.orEmpty().mapNotNull { t ->
                val w = runCatching { FoundWhen.valueOf(t.whenHint) }.getOrNull() ?: return@mapNotNull null
                FoundRow(t.title.replaceFirstChar { it.titlecase(Locale.ROOT) }, w, dayFor(w, today))
            }
            _ui.update { s -> if (ai.isNotEmpty()) s.copy(rows = ai, byAi = true, thinking = false) else s.copy(thinking = false) }
        }
    }

    fun toggle(i: Int) = _ui.update { s -> s.copy(rows = s.rows.mapIndexed { j, r -> if (j == i) r.copy(keep = !r.keep) else r }) }

    fun setWhen(i: Int, w: FoundWhen) {
        val today = time.today()
        _ui.update { s -> s.copy(rows = s.rows.mapIndexed { j, r -> if (j == i) r.copy(whenHint = w, on = dayFor(w, today)) else r }) }
    }

    fun add() {
        val chosen = _ui.value.rows.filter { it.keep }
        viewModelScope.launch {
            val now = time.now()
            val today = time.today()
            val n = chosen.count { r -> tasks.save(TaskInput(r.title, plannedDate = r.on), now = now, today = today) is Outcome.Ok }
            _ui.update { it.copy(added = n) }
        }
    }

    private fun dayFor(w: FoundWhen, today: LocalDate): LocalDate? = when (w) {
        FoundWhen.TODAY -> today
        FoundWhen.TOMORROW -> today.plusDays(1)
        FoundWhen.THIS_WEEK, FoundWhen.NONE -> null
    }

    private companion object {
        /** The AI payload limit leaves room for the prompt; longer text is read by the rules only. */
        const val AI_MAX_CHARS = 3_000
    }
}

@Composable
fun FindTasksScreen(initialText: String, onBack: () -> Unit, viewModel: FindTasksViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    var text by rememberSaveable { mutableStateOf(initialText) }
    var started by rememberSaveable { mutableStateOf(false) }
    if (!started && initialText.isNotBlank()) {
        started = true
        viewModel.find(initialText)
    }
    LazyColumn(
        Modifier.fillMaxSize().consoleGround(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = onBack)
                Caption(stringResource(R.string.find_caption), Modifier.padding(start = 14.dp), color = MaterialTheme.colorScheme.primary)
            }
        }
        item {
            Text(
                stringResource(R.string.find_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.enterAnimated(0),
            )
        }
        item {
            OutlinedTextField(
                text,
                { text = it.take(TEXT_MAX) },
                placeholder = { Text(stringResource(R.string.find_hint)) },
                minLines = 4,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item { CredPrimaryButton(stringResource(R.string.find_button), onClick = { viewModel.find(text) }, enabled = text.isNotBlank()) }
        ui.added?.let { n ->
            item { Caption(stringResource(R.string.find_added, n), color = MaterialTheme.colorScheme.tertiary) }
            return@LazyColumn
        }
        if (ui.thinking) item { Caption(stringResource(R.string.find_thinking), live = true) }
        if (ui.rows.isNotEmpty()) {
            item { Caption(stringResource(if (ui.byAi) R.string.find_by_ai else R.string.find_by_rules, ui.rows.size)) }
        } else if (!ui.thinking && started) {
            item { Text(stringResource(R.string.find_none), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        itemsIndexed(ui.rows) { i, r ->
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = r.keep, onCheckedChange = { viewModel.toggle(i) })
                    Text(r.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground)
                }
                Row(Modifier.padding(start = 48.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WHENS.forEach { (w, label) -> OptionKey(stringResource(label), r.whenHint == w, { viewModel.setWhen(i, w) }) }
                }
            }
        }
        if (ui.rows.any { it.keep }) {
            item { CredPrimaryButton(stringResource(R.string.find_add, ui.rows.count { it.keep }), onClick = viewModel::add) }
        }
    }
}

private val WHENS = listOf(
    FoundWhen.TODAY to R.string.find_today,
    FoundWhen.TOMORROW to R.string.find_tomorrow,
    FoundWhen.NONE to R.string.find_someday,
)

private const val TEXT_MAX = 8_000
