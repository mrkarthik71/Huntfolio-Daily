package app.assistant.ui.extras

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.assistant.R
import app.assistant.domain.engine.report.WeeklyReport
import app.assistant.domain.engine.report.WeeklyReports
import app.assistant.domain.format.MoneyFormatter
import app.assistant.domain.model.GoalPeriod
import app.assistant.domain.model.Paise
import app.assistant.domain.model.PeriodInstance
import app.assistant.domain.model.PromptType
import app.assistant.domain.port.Advisor
import app.assistant.domain.port.HabitStore
import app.assistant.domain.port.PaperStore
import app.assistant.domain.port.ReflectionStore
import app.assistant.domain.port.ReviewAdvice
import app.assistant.domain.port.ReviewFacts
import app.assistant.domain.port.SpendingReportRepository
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.ApexIcons
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.study.formatShort
import app.assistant.ui.study.hm
import app.assistant.ui.upkeep.UpkeepFrame
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

data class WeeklyReportUi(
    val weeksBack: Int = 0,
    val report: WeeklyReport? = null,
    val aiSummary: String? = null,
    val aiPoints: List<String> = emptyList(),
    val aiBusy: Boolean = false,
    val aiUnavailable: Boolean = false,
)

/** The week in numbers: study, focus, habits, spending, mood and reading. AI may word it, numbers stay from rules. */
@HiltViewModel
@Suppress("LongParameterList") // one source per part of the week
class WeeklyReportViewModel @Inject constructor(
    private val study: StudyStore,
    private val habits: HabitStore,
    private val reflection: ReflectionStore,
    private val spending: SpendingReportRepository,
    private val paper: PaperStore,
    private val advisor: Advisor,
    private val time: TimeSource,
) : ViewModel() {
    private val _ui = MutableStateFlow(WeeklyReportUi())
    val ui: StateFlow<WeeklyReportUi> = _ui.asStateFlow()
    private var loading: Job? = null

    init {
        load(0)
    }

    fun load(weeksBack: Int) {
        val back = weeksBack.coerceIn(0, MAX_BACK)
        _ui.value = WeeklyReportUi(weeksBack = back)
        loading?.cancel()
        loading = viewModelScope.launch {
            val r = runCatching { build(time.today().minusWeeks(back.toLong())) }.getOrNull()
            _ui.update { it.copy(report = r) }
        }
    }

    private suspend fun build(day: LocalDate): WeeklyReport {
        val today = time.today()
        val zone = time.zone()
        val (from, to) = WeeklyReports.weekOf(day)
        val before = from.minusDays(DAYS)
        val logs = study.plansNow().flatMap { study.logsNow(it.id) }
        val sessions = reflection.sessions(from.atStartOfDay(zone).toInstant(), to.plusDays(1).atStartOfDay(zone).toInstant()).first()
        val (done, planned) = WeeklyReports.habits(habits.habitsNow(), habits.checks(from, to).first(), from, to, today)
        val moods = reflection.moods(from, to).first()
        val reads = paper.readItems().first()
        return WeeklyReport(
            from = from,
            to = to,
            studyMinutes = WeeklyReports.studyMinutes(logs, from, to),
            studyMinutesBefore = WeeklyReports.studyMinutes(logs, before, from.minusDays(1)),
            studyDays = WeeklyReports.studyDays(logs, from, to),
            focusMinutes = WeeklyReports.focusMinutes(sessions),
            focusSessions = sessions.count { it.endedAt != null },
            habitDone = done,
            habitPlanned = planned,
            spentPaise = runCatching { spending.weekly(PeriodInstance(GoalPeriod.WEEK, from, to)).total.value }.getOrDefault(0),
            spentBeforePaise = runCatching { spending.weekly(PeriodInstance(GoalPeriod.WEEK, before, from.minusDays(1))).total.value }.getOrDefault(0),
            moodAverageTenths = WeeklyReports.moodTenths(moods),
            moodDays = moods.size,
            readCount = reads.count { r -> r.readOn?.let { !it.isBefore(from) && !it.isAfter(to) } == true },
            unreadCount = reads.count { it.unread },
        )
    }

    /** Asks for AI wording of the counted facts. Off or failing AI leaves the rule numbers as they are. */
    fun summarise() {
        val r = _ui.value.report ?: return
        _ui.update { it.copy(aiBusy = true, aiUnavailable = false) }
        viewModelScope.launch {
            when (val a = advisor.review(PromptType.WEEKLY_REVIEW, ReviewFacts(numbers = r.numbers()))) {
                is ReviewAdvice.Wording -> _ui.update { u -> u.copy(aiBusy = false, aiSummary = a.summary, aiPoints = a.suggestions.map { it.text }) }
                is ReviewAdvice.Unavailable -> _ui.update { it.copy(aiBusy = false, aiUnavailable = true) }
            }
        }
    }

    private companion object {
        const val MAX_BACK = 12
        const val DAYS = 7L
    }
}

@Composable
fun WeeklyReportScreen(onBack: () -> Unit, viewModel: WeeklyReportViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val speaker = rememberSpeaker()
    val r = ui.report
    val spoken = r?.let { spokenWeek(it) }.orEmpty()
    UpkeepFrame(stringResource(R.string.week_report_caption), stringResource(R.string.week_report_title), onBack, onAdd = null) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PillButton("‹", onClick = {
                    viewModel.load(ui.weeksBack + 1)
                }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
                Text(
                    r?.let { formatShort(it.from) + " – " + formatShort(it.to) }.orEmpty(),
                    style = app.assistant.ui.designsystem.AssistantType.Readout,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.weight(1f),
                )
                if (ui.weeksBack >
                    0
                ) {
                    PillButton("›", onClick = {
                        viewModel.load(ui.weeksBack - 1)
                    }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
                }
                if (r != null) {
                    KeyButton(
                        ApexIcons.Speaker,
                        stringResource(if (speaker.speaking) R.string.speak_stop else R.string.speak_listen),
                        onClick = { speaker.toggle(spoken) },
                        tint = if (speaker.speaking) AssistantColors.Signal else MaterialTheme.colorScheme.onBackground,
                    )
                }
            }
        }
        if (r == null) return@UpkeepFrame
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReadoutTile(
                    stringResource(R.string.week_report_study),
                    hm(r.studyMinutes),
                    Modifier.weight(1f),
                    note = change(
                        r.studyMinutes - r.studyMinutesBefore,
                        minutes = true,
                    ),
                )
                ReadoutTile(
                    stringResource(R.string.week_report_focus),
                    hm(r.focusMinutes),
                    Modifier.weight(1f),
                    note = pluralStringResource(R.plurals.week_report_sessions, r.focusSessions, r.focusSessions),
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReadoutTile(
                    stringResource(R.string.week_report_habits),
                    r.habitPercent?.let { "$it%" } ?: "—",
                    Modifier.weight(1f),
                    note = stringResource(R.string.week_report_of, r.habitDone, r.habitPlanned),
                )
                ReadoutTile(
                    stringResource(R.string.week_report_spent),
                    MoneyFormatter.format(Paise(r.spentPaise)),
                    Modifier.weight(1f),
                    note = change(((r.spentPaise - r.spentBeforePaise) / PAISE).toInt(), minutes = false),
                    noteColor = if (r.spentPaise > r.spentBeforePaise) AssistantColors.Signal else MaterialTheme.colorScheme.secondary,
                )
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ReadoutTile(
                    stringResource(R.string.week_report_mood),
                    r.moodAverageTenths?.let { "${it / TEN}.${it % TEN}" } ?: "—",
                    Modifier.weight(1f),
                    note = pluralStringResource(R.plurals.week_report_days, r.moodDays, r.moodDays),
                )
                ReadoutTile(
                    stringResource(R.string.week_report_reading),
                    r.readCount.toString(),
                    Modifier.weight(1f),
                    note = stringResource(R.string.week_report_unread, r.unreadCount),
                )
            }
        }
        item { AiPanel(ui, viewModel::summarise) }
    }
}

@Composable
private fun AiPanel(ui: WeeklyReportUi, onAsk: () -> Unit) {
    Column(Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Caption(stringResource(R.string.week_report_ai))
        ui.aiSummary?.let { Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onBackground) }
        ui.aiPoints.forEach { Text("· $it", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (ui.aiUnavailable) Caption(stringResource(R.string.week_report_ai_off))
        if (ui.aiSummary == null && !ui.aiBusy) PillButton(stringResource(R.string.week_report_ai_ask), onClick = onAsk)
        if (ui.aiBusy) Caption(stringResource(R.string.week_report_ai_busy))
    }
}

/** "+40 min vs last week" / "−₹300 vs last week"; null when there is no change. */
@Composable
private fun change(delta: Int, minutes: Boolean): String? {
    if (delta == 0) return null
    val sign = if (delta > 0) "+" else "−"
    val amount = if (minutes) hm(kotlin.math.abs(delta)) else MoneyFormatter.format(Paise(kotlin.math.abs(delta).toLong() * PAISE))
    return stringResource(R.string.week_report_vs, sign + amount)
}

@Composable
private fun spokenWeek(r: WeeklyReport): String = listOfNotNull(
    stringResource(R.string.speak_week_study, hm(r.studyMinutes), r.studyDays),
    r.habitPercent?.let { stringResource(R.string.speak_week_habits, it) },
    stringResource(R.string.speak_week_spent, MoneyFormatter.format(Paise(r.spentPaise))),
    if (r.unreadCount > 0) stringResource(R.string.speak_week_unread, r.unreadCount) else null,
).joinToString(" ")

private const val PAISE = 100
private const val TEN = 10
