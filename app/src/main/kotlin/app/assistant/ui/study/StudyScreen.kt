package app.assistant.ui.study

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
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
import app.assistant.domain.engine.study.ExamKind
import app.assistant.domain.engine.study.StudyDay
import app.assistant.domain.engine.study.StudyPlan
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.engine.study.StudyProgress
import app.assistant.domain.engine.study.StudySlot
import app.assistant.domain.engine.study.StudySubject
import app.assistant.domain.model.NotificationType
import app.assistant.domain.port.ClassSlot
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.ApexIcons
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.AssistantType
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.ReadoutRow
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.DatePickDialog
import app.assistant.ui.life.GroupCaption
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.LifeViewModel
import app.assistant.ui.life.NotifySwitch
import app.assistant.ui.life.NotifyToggle
import app.assistant.ui.life.OptionKey
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject

data class StudyUi(
    val loaded: Boolean = false,
    val plans: List<StudyPlan> = emptyList(),
    val active: StudyPlan? = null,
    val today: StudyDay? = null,
    val doneKeys: Set<String> = emptySet(),
    val progress: StudyProgress? = null,
    val classesToday: List<ClassSlot> = emptyList(),
    val timerBySubject: Map<String, Int> = emptyMap(),
)

/** Study plans made by [StudyPlanner] from a template; ticking a slot only records it on the device. */
@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class StudyViewModel @Inject constructor(private val store: StudyStore, private val time: TimeSource, notify: NotifySwitch) :
    LifeViewModel(notify, NotificationType.STUDY) {
    private val selected = MutableStateFlow<Long?>(null)

    private val active = combine(store.plans(), selected) { plans, sel -> plans to (plans.firstOrNull { it.id == sel } ?: plans.firstOrNull()) }

    val ui: StateFlow<StudyUi> = active.flatMapLatest { (plans, plan) ->
        val logs = plan?.let { store.logs(it.id) } ?: flowOf(emptyList())
        combine(logs, store.classes()) { l, classes ->
            val today = time.today()
            StudyUi(
                loaded = true,
                plans = plans,
                active = plan,
                today = plan?.let { StudyPlanner.day(it, today) },
                doneKeys = l.filter { it.day == today }.map { it.key }.toSet(),
                timerBySubject = l.filter { it.day == today && StudyPlanner.isTimerKey(it.key) && it.subject != null }
                    .groupBy { it.subject!! }.mapValues { e -> e.value.sumOf { it.minutes } },
                progress = plan?.let { StudyPlanner.progress(it, l, today) },
                classesToday = classes.filter { it.day == today.dayOfWeek },
            )
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), StudyUi())

    val today: LocalDate get() = time.today()

    fun select(id: Long) {
        selected.value = id
    }

    fun toggle(slot: StudySlot, done: Boolean) {
        val plan = ui.value.active ?: return
        replanAfter { store.setDone(plan.id, time.today(), slot.key, slot.subject, slot.minutes, done) }
    }

    /** Saving a plan with a reminder time turns study notifications on, since the User asked for one. */
    fun save(plan: StudyPlan) {
        if (plan.remindMinute != null && !notifyOn.value) setNotify(true)
        replanAfter { selected.value = store.savePlan(plan) }
    }

    fun delete(id: Long) {
        replanAfter {
            store.deletePlan(id)
            selected.value = null
        }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

private enum class StudyTab(val label: Int) { DAYS(R.string.study_tab_days), WEEKS(R.string.study_tab_weeks), SUBJECTS(R.string.study_tab_subjects) }

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun StudyScreen(onBack: (() -> Unit)?, onOpenTimetable: () -> Unit, onOpenTimer: (String) -> Unit, viewModel: StudyViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val notify by viewModel.notifyOn.collectAsStateWithLifecycle()
    var editing by rememberSaveable { mutableStateOf<String?>(null) } // template kind name, or "edit"
    var tab by rememberSaveable { mutableStateOf(StudyTab.DAYS) }
    var shownDays by rememberSaveable { mutableIntStateOf(PAGE_DAYS) }
    val plan = ui.active
    LazyColumn(
        Modifier.fillMaxSize().consoleGround(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (onBack != null) KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = onBack)
                Caption(
                    stringResource(R.string.study_caption),
                    Modifier.padding(start = if (onBack != null) 14.dp else 0.dp).weight(1f),
                    color = MaterialTheme.colorScheme.primary,
                )
                KeyButton(ApexIcons.Today, stringResource(R.string.timetable_title), onClick = onOpenTimetable)
                KeyButton(
                    Icons.Filled.Add,
                    stringResource(R.string.study_new),
                    onClick = { editing = ExamKind.UPSC.name },
                    modifier = Modifier.padding(start = 8.dp),
                    tint = MaterialTheme.colorScheme.primary,
                )
            }
        }
        item {
            Text(
                plan?.name ?: stringResource(R.string.study_title),
                style = MaterialTheme.typography.displaySmall,
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.enterAnimated(0),
            )
        }
        if (ui.plans.size > 1) {
            item {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ui.plans.forEach { p -> OptionKey(p.name, p.id == plan?.id, { viewModel.select(p.id) }) }
                }
            }
        }
        if (plan == null) {
            if (ui.loaded) {
                item {
                    Text(stringResource(R.string.study_empty), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                item {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        STUDY_TEMPLATES.forEach { t -> OptionKey(stringResource(t.label), false, { editing = t.kind.name }) }
                    }
                }
            }
            item { TimetableLink(ui.classesToday, onOpenTimetable) }
        } else {
            item { ProgressTiles(plan, ui) }
            item { TodayCard(ui, onToggle = viewModel::toggle, onOpenTimer = onOpenTimer) }
            item { NotifyToggle(notify, stringResource(R.string.study_notify), stringResource(R.string.study_notify_reason), viewModel::setNotify) }
            if (ui.classesToday.isNotEmpty()) item { TimetableLink(ui.classesToday, onOpenTimetable) }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    StudyTab.entries.forEach { t -> OptionKey(stringResource(t.label), tab == t, { tab = t }) }
                }
            }
            item {
                when (tab) {
                    StudyTab.DAYS -> DaysTable(plan, viewModel.today, shownDays, onMore = { shownDays += PAGE_DAYS })
                    StudyTab.WEEKS -> WeeksTable(plan, viewModel.today)
                    StudyTab.SUBJECTS -> SubjectsTable(ui.progress)
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TextButton(onClick = { editing = EDIT }) { Text(stringResource(R.string.study_edit)) }
                    TextButton(onClick = { viewModel.delete(plan.id) }) { Text(stringResource(R.string.life_delete)) }
                }
            }
        }
    }
    editing?.let { key ->
        val existing = if (key == EDIT) plan else null
        PlanSheet(
            existing = existing,
            initialKind = existing?.kind ?: ExamKind.valueOf(key),
            today = viewModel.today,
            onDismiss = { editing = null },
            onSave = viewModel::save,
        )
    }
}

@Composable
private fun ProgressTiles(plan: StudyPlan, ui: StudyUi) {
    val p = ui.progress ?: return
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ReadoutTile(stringResource(R.string.study_days_left), p.daysLeft.toString(), Modifier.weight(1f), note = formatShort(plan.examOn))
            ReadoutTile(stringResource(R.string.study_streak), p.streak.toString(), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            val pct = if (p.plannedToDate > 0) p.doneToDate * PERCENT / p.plannedToDate else 0
            ReadoutTile(stringResource(R.string.study_done), "$pct%", Modifier.weight(1f), note = hm(p.doneToDate) + " / " + hm(p.plannedToDate))
            ReadoutTile(
                stringResource(R.string.study_phase),
                ui.today?.phase?.let { phaseLabel(it) } ?: "—",
                Modifier.weight(1f),
                note = hm(plan.minutesPerDay) + " " + stringResource(R.string.study_per_day),
            )
        }
    }
}

@Composable
private fun TodayCard(ui: StudyUi, onToggle: (StudySlot, Boolean) -> Unit, onOpenTimer: (String) -> Unit) {
    val day = ui.today ?: return
    Column(Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Caption(stringResource(R.string.study_today), color = MaterialTheme.colorScheme.primary, live = true)
        if (day.slots.isEmpty()) {
            Text(stringResource(R.string.study_no_slots), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        day.slots.forEach { s -> SlotRow(s, s.key in ui.doneKeys, onToggle, s.subject?.let { ui.timerBySubject[it] } ?: 0) }
        val next = day.slots.firstOrNull { it.key !in ui.doneKeys && it.subject != null }?.subject.orEmpty()
        PillButton(stringResource(R.string.pomo_start_for), onClick = { onOpenTimer(next) }, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun SlotRow(s: StudySlot, done: Boolean, onToggle: (StudySlot, Boolean) -> Unit, timerMinutes: Int = 0) {
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp), verticalAlignment = Alignment.CenterVertically) {
        Checkbox(checked = done, onCheckedChange = { onToggle(s, it) })
        Text(
            slotLabel(s),
            style = MaterialTheme.typography.bodyLarge,
            color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.weight(1f),
        )
        Text(
            if (timerMinutes > 0 && !done) hm(timerMinutes) + " / " + hm(s.minutes) else hm(s.minutes),
            style = AssistantType.Readout.copy(fontSize = MaterialTheme.typography.labelLarge.fontSize),
            color = MaterialTheme.colorScheme.secondary,
        )
    }
}

@Composable
private fun TimetableLink(classes: List<ClassSlot>, onOpen: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen)) {
        GroupCaption(stringResource(R.string.timetable_today))
        if (classes.isEmpty()) {
            Text(
                stringResource(R.string.timetable_open),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(4.dp),
            )
        }
        classes.forEach { c -> ReadoutRow(clock(c.startMinute), c.title, trailing = c.place.ifBlank { null }) }
    }
}

@Composable
private fun DaysTable(plan: StudyPlan, today: LocalDate, shown: Int, onMore: () -> Unit) {
    val from = maxOf(today, plan.startOn)
    val days = StudyPlanner.days(plan, from, shown)
    Column(Modifier.fillMaxWidth().recessedWell(MaterialTheme.shapes.large).padding(12.dp)) {
        TableHeader(stringResource(R.string.study_col_day), stringResource(R.string.study_col_plan))
        days.forEach { d ->
            HorizontalDivider(color = AssistantColors.Well)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(Modifier.width(DATE_COL)) {
                    Text(
                        formatShort(d.date),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = AssistantType.Mono),
                        color = if (d.date == today) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                    d.phase?.let { Caption(phaseLabel(it)) }
                }
                Column(Modifier.weight(1f)) {
                    d.slots.forEach { s ->
                        Row {
                            Text(
                                slotLabel(s),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                hm(s.minutes),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AssistantType.Mono),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }
            }
        }
        if (from.plusDays(shown.toLong()).isBefore(plan.examOn)) {
            TextButton(onClick = onMore) { Text(stringResource(R.string.study_more)) }
        }
    }
}

@Composable
private fun WeeksTable(plan: StudyPlan, today: LocalDate) {
    val weeks = StudyPlanner.weeks(plan)
    Column(Modifier.fillMaxWidth().recessedWell(MaterialTheme.shapes.large).padding(12.dp)) {
        TableHeader(stringResource(R.string.study_col_week), stringResource(R.string.study_col_focus))
        weeks.forEach { w ->
            val now = !today.isBefore(w.from) && !today.isAfter(w.to)
            HorizontalDivider(color = AssistantColors.Well)
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                Column(Modifier.width(DATE_COL)) {
                    Text(
                        stringResource(R.string.study_week_n, w.index),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = AssistantType.Mono),
                        color = if (now) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onBackground,
                    )
                    Caption(formatShort(w.from))
                    Caption(phaseLabel(w.phase))
                }
                Column(Modifier.weight(1f)) {
                    w.bySubject.take(WEEK_SUBJECTS).forEach { (name, m) ->
                        Row {
                            Text(
                                name,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onBackground,
                                modifier = Modifier.weight(1f),
                            )
                            Text(
                                hm(m),
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = AssistantType.Mono),
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                    if (w.bySubject.isEmpty()) Text(stringResource(R.string.study_slot_mock), style = MaterialTheme.typography.bodySmall)
                    Caption(stringResource(R.string.study_week_total, hm(w.minutes)))
                }
            }
        }
    }
}

@Composable
private fun SubjectsTable(progress: StudyProgress?) {
    val p = progress ?: return
    Column(Modifier.fillMaxWidth().recessedWell(MaterialTheme.shapes.large).padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        p.subjects.forEach { s ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row {
                    Text(s.name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
                    Text(
                        hm(s.doneMinutes) + " / " + hm(s.plannedMinutes),
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = AssistantType.Mono),
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                val f = if (s.plannedMinutes > 0) (s.doneMinutes.toFloat() / s.plannedMinutes).coerceIn(0f, 1f) else 0f
                LinearProgressIndicator(
                    progress = { f },
                    modifier = Modifier.fillMaxWidth(),
                    color = if (f >= 1f) AssistantColors.Good else MaterialTheme.colorScheme.primary,
                    trackColor = AssistantColors.Well,
                )
            }
        }
    }
}

@Composable
private fun TableHeader(left: String, right: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Caption(left, Modifier.width(DATE_COL))
        Caption(right)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanSheet(existing: StudyPlan?, initialKind: ExamKind, today: LocalDate, onDismiss: () -> Unit, onSave: (StudyPlan) -> Unit) {
    var kind by rememberSaveable { mutableStateOf(initialKind) }
    val t = templateOf(kind)
    val templateNames = t.subjects.map { (res, w) -> stringResource(res) to w }
    val templateLabel = stringResource(t.label)
    val dailyLabel = t.daily?.let { stringResource(it) }.orEmpty()
    var name by rememberSaveable(kind) { mutableStateOf(existing?.name ?: templateLabel) }
    var subjects by rememberSaveable(kind) {
        mutableStateOf(existing?.subjects?.joinToString(", ") { it.name } ?: templateNames.joinToString(", ") { it.first })
    }
    var daily by rememberSaveable(kind) { mutableStateOf(existing?.daily ?: dailyLabel) }
    var hours by rememberSaveable(kind) { mutableIntStateOf(existing?.minutesPerDay?.div(MINUTES_IN_HOUR) ?: t.hours) }
    var examOn by rememberSaveable { mutableStateOf(existing?.examOn ?: today.plusDays(DEFAULT_DAYS)) }
    var review by rememberSaveable { mutableStateOf(existing?.reviewDay != null || existing == null) }
    var picking by rememberSaveable { mutableStateOf(false) }
    var remindOn by rememberSaveable { mutableStateOf(existing?.remindMinute != null) }
    var remindAt by rememberSaveable { mutableIntStateOf(existing?.remindMinute ?: DEFAULT_REMIND) }
    LifeSheet(stringResource(if (existing == null) R.string.study_new else R.string.study_edit), onDismiss) {
        if (existing == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                STUDY_TEMPLATES.forEach { x -> OptionKey(stringResource(x.label), kind == x.kind, { kind = x.kind }) }
            }
        }
        LifeField(name, { name = it.take(NAME_MAX) }, stringResource(R.string.study_name))
        Caption(stringResource(R.string.study_exam_date))
        PillButton(
            formatShort(examOn),
            onClick = { picking = true },
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurface,
        )
        Caption(stringResource(R.string.study_hours))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HOURS.forEach { h -> OptionKey(h.toString(), hours == h, { hours = h }) }
        }
        LifeField(subjects, { subjects = it.take(SUBJECTS_MAX) }, stringResource(R.string.study_subjects))
        Caption(stringResource(R.string.study_subjects_hint))
        LifeField(daily, { daily = it.take(NAME_MAX) }, stringResource(R.string.study_daily))
        NotifyToggle(review, stringResource(R.string.study_review), stringResource(R.string.study_review_why), { review = it })
        ReminderPicker(remindOn, remindAt, { remindOn = it }, { remindAt = it })
        val list = parseSubjects(subjects, templateNames.toMap(), existing?.subjects)
        val start = existing?.startOn ?: today
        CredPrimaryButton(stringResource(R.string.life_save), onClick = {
            onSave(
                StudyPlan(
                    id = existing?.id ?: 0,
                    name = name.ifBlank { templateLabel },
                    kind = kind,
                    startOn = start,
                    examOn = examOn,
                    minutesPerDay = hours * MINUTES_IN_HOUR,
                    subjects = list,
                    daily = daily,
                    dailyMinutes = dailyMinutesFor(daily, existing, t),
                    reviewDay = if (review) DayOfWeek.SUNDAY else null,
                    remindMinute = remindAt.takeIf { remindOn },
                ),
            )
            onDismiss()
        }, enabled = list.isNotEmpty() && examOn.isAfter(start))
    }
    if (picking) {
        DatePickDialog(examOn, onPick = {
            examOn = it
            picking = false
        }, onDismiss = { picking = false })
    }
}

@Composable
private fun ReminderPicker(on: Boolean, minute: Int, onOn: (Boolean) -> Unit, onMinute: (Int) -> Unit) {
    var picking by rememberSaveable { mutableStateOf(false) }
    NotifyToggle(on, stringResource(R.string.study_remind), stringResource(R.string.study_remind_why, clock(minute)), onOn)
    if (on) {
        PillButton(
            clock(minute),
            onClick = { picking = true },
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurface,
        )
    }
    if (picking) {
        app.assistant.ui.life.TimePickDialog(java.time.LocalTime.of(minute / MINUTES_IN_HOUR, minute % MINUTES_IN_HOUR), onPick = {
            onMinute(it.hour * MINUTES_IN_HOUR + it.minute)
            picking = false
        }, onDismiss = { picking = false })
    }
}

private fun dailyMinutesFor(daily: String, existing: StudyPlan?, t: StudyTemplate): Int = when {
    daily.isBlank() -> 0
    (existing?.dailyMinutes ?: 0) > 0 -> existing!!.dailyMinutes
    t.dailyMinutes > 0 -> t.dailyMinutes
    else -> DEFAULT_DAILY
}

/** "Polity, History" → subjects; known names keep their template or previous weight, new ones get 2. */
internal fun parseSubjects(text: String, template: Map<String, Int>, previous: List<StudySubject>?): List<StudySubject> {
    val old = previous.orEmpty().associate { it.name.lowercase() to it.weight }
    val known = template.mapKeys { it.key.lowercase() }
    return text.split(',', '\n').map { it.trim() }.filter { it.isNotEmpty() }.distinctBy { it.lowercase() }.take(MAX_SUBJECTS).map { n ->
        StudySubject(n.take(NAME_MAX), old[n.lowercase()] ?: known[n.lowercase()] ?: NEW_WEIGHT)
    }
}

/** A small Today card: what to study today, each slot ticked off right there. */
@Composable
fun StudyTodayPanel(onOpen: () -> Unit, viewModel: StudyViewModel = hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val day = ui.today ?: return
    val p = ui.progress ?: return
    if (day.slots.isEmpty()) return
    Column(Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Caption(stringResource(R.string.study_today_caption, p.daysLeft), color = MaterialTheme.colorScheme.primary, live = true)
        day.slots.forEach { s -> SlotRow(s, s.key in ui.doneKeys, viewModel::toggle, s.subject?.let { ui.timerBySubject[it] } ?: 0) }
        ui.classesToday.take(TODAY_CLASSES).forEach { c -> ReadoutRow(clock(c.startMinute), c.title, trailing = c.place.ifBlank { null }) }
        PillButton(
            stringResource(R.string.study_open),
            onClick = onOpen,
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurface,
        )
    }
}

private val shortDate = DateTimeFormatter.ofPattern("EEE d MMM", Locale.getDefault())

fun formatShort(d: LocalDate): String = d.format(shortDate)

fun clock(minute: Int): String = "%02d:%02d".format(Locale.ROOT, minute / MINUTES_IN_HOUR, minute % MINUTES_IN_HOUR)

private const val EDIT = "edit"
private const val PAGE_DAYS = 14
private const val PERCENT = 100
private const val WEEK_SUBJECTS = 4
private const val TODAY_CLASSES = 3
private const val NAME_MAX = 60
private const val SUBJECTS_MAX = 600
private const val MAX_SUBJECTS = 20
private const val NEW_WEIGHT = 2
private const val DEFAULT_DAYS = 180L
private const val DEFAULT_DAILY = 30
private const val DEFAULT_REMIND = 18 * 60
private val HOURS = listOf(2, 3, 4, 5, 6, 8, 10, 12)
private val DATE_COL = 96.dp
