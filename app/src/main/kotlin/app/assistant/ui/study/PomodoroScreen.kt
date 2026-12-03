package app.assistant.ui.study

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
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
import app.assistant.domain.engine.study.PomodoroRules
import app.assistant.domain.engine.study.StudyPlan
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.engine.study.StudyTimer
import app.assistant.domain.engine.study.StudyTimerKeeper
import app.assistant.domain.engine.study.TimerPhase
import app.assistant.domain.model.NotificationType
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.Dial
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.LifeViewModel
import app.assistant.ui.life.NotifySwitch
import app.assistant.ui.life.OptionKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import javax.inject.Inject

/**
 * The study timer (Pomodoro): focus rounds with short breaks and a long break every fourth round.
 * The timer is saved, so it keeps running with the screen off; an alarm tells the User when a round
 * or break ends. Finished focus minutes are added to the active study plan for the chosen subject.
 */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class PomodoroViewModel @Inject constructor(private val store: StudyStore, private val time: TimeSource, notify: NotifySwitch) :
    LifeViewModel(notify, NotificationType.STUDY) {
    private val keeper = StudyTimerKeeper(store)

    val timer: StateFlow<StudyTimer?> = store.timer().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val plan: StateFlow<StudyPlan?> = store.plans().map { it.firstOrNull() }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    /** Timer minutes recorded today in the active plan. */
    val todayMinutes: StateFlow<Int> = store.plans().map { it.firstOrNull() }.flatMapLatest { p ->
        if (p == null) {
            flowOf(0)
        } else {
            store.logs(p.id).map { l -> l.filter { it.day == time.today() && StudyPlanner.isTimerKey(it.key) }.sumOf { it.minutes } }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), 0)

    init {
        tick()
    }

    fun nowMillis(): Long = time.now().toEpochMilli()

    /** Catches up phases that ended while the screen was away. */
    fun tick() {
        viewModelScope.launch { keeper.catchUp(time.now(), time.today()) }
    }

    /** Starting the timer turns on its alerts, since the User asked for a timer. */
    fun start(subject: String, preset: Triple<Int, Int, Int>) {
        if (!notifyOn.value) setNotify(true)
        replanAfter {
            val planId = store.plansNow().firstOrNull()?.id
            val t = PomodoroRules.idle(planId, subject.trim(), preset.first, preset.second, preset.third)
            store.saveTimer(PomodoroRules.startFocus(t, time.now()))
        }
    }

    fun nextRound() {
        val t = timer.value ?: return
        replanAfter { store.saveTimer(PomodoroRules.startFocus(t, time.now())) }
    }

    fun skip() {
        val t = timer.value ?: return
        replanAfter { keeper.apply(t, PomodoroRules.skip(t, time.now()), time.today()) }
    }

    fun stop() {
        val t = timer.value ?: return
        replanAfter {
            keeper.apply(t, PomodoroRules.stop(t, time.now()), time.today())
            store.saveTimer(null)
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun PomodoroScreen(initialSubject: String, onBack: () -> Unit, viewModel: PomodoroViewModel = hiltViewModel()) {
    val timer by viewModel.timer.collectAsStateWithLifecycle()
    val plan by viewModel.plan.collectAsStateWithLifecycle()
    val today by viewModel.todayMinutes.collectAsStateWithLifecycle()
    var now by remember { mutableLongStateOf(viewModel.nowMillis()) }
    val t = timer
    LaunchedEffect(t) {
        while (t != null && t.startedAt != null) {
            now = viewModel.nowMillis()
            if (now >= (t.endsAt?.toEpochMilli() ?: Long.MAX_VALUE)) {
                viewModel.tick()
                break
            }
            delay(TICK_MS)
        }
    }
    Column(
        Modifier.fillMaxSize().consoleGround().statusBarsPadding().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = onBack)
            Caption(
                stringResource(R.string.pomo_caption),
                Modifier.padding(start = 14.dp).weight(1f),
                color = MaterialTheme.colorScheme.primary,
                live = t?.startedAt != null,
            )
        }
        if (t == null) {
            SetUp(initialSubject, plan, onStart = viewModel::start)
        } else {
            Running(t, now, onNext = viewModel::nextRound, onSkip = viewModel::skip, onStop = viewModel::stop)
        }
        ReadoutTile(stringResource(R.string.pomo_today), hm(today), Modifier.fillMaxWidth(), note = plan?.name)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetUp(initialSubject: String, plan: StudyPlan?, onStart: (String, Triple<Int, Int, Int>) -> Unit) {
    var subject by rememberSaveable { mutableStateOf(initialSubject) }
    var preset by rememberSaveable { mutableIntStateOf(0) }
    Text(stringResource(R.string.pomo_title), style = MaterialTheme.typography.displaySmall, color = MaterialTheme.colorScheme.onBackground)
    val subjects = plan?.subjects?.map { it.name }.orEmpty()
    if (subjects.isNotEmpty()) {
        Caption(stringResource(R.string.pomo_subject))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            subjects.forEach { n -> OptionKey(n, subject == n, { subject = n }) }
        }
    }
    LifeField(subject, { subject = it.take(SUBJECT_MAX) }, stringResource(R.string.pomo_what))
    Caption(stringResource(R.string.pomo_length))
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        PomodoroRules.PRESETS.forEachIndexed { i, p -> OptionKey(stringResource(R.string.pomo_preset, p.first, p.second), preset == i, { preset = i }) }
    }
    CredPrimaryButton(stringResource(R.string.pomo_start), onClick = { onStart(subject, PomodoroRules.PRESETS[preset]) })
    Text(stringResource(R.string.pomo_reason), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun Running(t: StudyTimer, now: Long, onNext: () -> Unit, onSkip: () -> Unit, onStop: () -> Unit) {
    val start = t.startedAt
    val total = t.minutes * MS_PER_MIN
    val left = if (start == null) total else (start.toEpochMilli() + total - now).coerceIn(0, total)
    val phaseText = when (t.phase) {
        TimerPhase.FOCUS -> stringResource(R.string.pomo_phase_focus)
        TimerPhase.BREAK -> stringResource(if (t.minutes == t.longBreakMinutes) R.string.pomo_phase_long else R.string.pomo_phase_break)
        TimerPhase.IDLE -> stringResource(R.string.pomo_phase_ready)
    }
    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
        if (t.subject.isNotBlank()) Text(t.subject, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        Dial(
            if (start == null) 0f else 1f - left.toFloat() / total,
            clock(left),
            phaseText,
            size = DIAL,
            color = if (t.phase == TimerPhase.BREAK) AssistantColors.Good else MaterialTheme.colorScheme.primary,
        )
        RoundDots(t)
    }
    if (t.phase == TimerPhase.IDLE) {
        CredPrimaryButton(stringResource(R.string.pomo_next_round, t.round + 1), onClick = onNext)
    } else {
        CredPrimaryButton(stringResource(if (t.phase == TimerPhase.FOCUS) R.string.pomo_skip_focus else R.string.pomo_skip_break), onClick = onSkip)
    }
    TextButton(onClick = onStop, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.pomo_stop), color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** One dot per round until the long break; finished ones rise out of the well. */
@Composable
private fun RoundDots(t: StudyTimer) {
    val inSet = t.round % t.roundsBeforeLong
    val filled = if (t.round > 0 && inSet == 0) t.roundsBeforeLong else inSet
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(t.roundsBeforeLong) { i ->
            Box(Modifier.size(DOT).let { if (i < filled) it.raisedPanel(CircleShape, elevation = 4.dp) else it.recessedWell(CircleShape) })
        }
        Caption(stringResource(R.string.pomo_rounds, t.round))
    }
}

private fun clock(ms: Long): String {
    val s = Duration.ofMillis(ms).seconds
    return "%02d:%02d".format(java.util.Locale.ROOT, s / SEC_PER_MIN, s % SEC_PER_MIN)
}

private const val MS_PER_MIN = 60_000L
private const val SEC_PER_MIN = 60L
private const val TICK_MS = 1_000L
private const val SUBJECT_MAX = 60
private val DIAL = 240.dp
private val DOT = 14.dp
