package app.assistant.ui.create

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.assistant.R
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentPlan
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.ui.common.formatShortDate
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.Dial
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.designsystem.pressScale
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.OptionKey

/** What the Create tab can do; kept apart from the view model so the screenshot test can drive it. */
data class CreateActions(
    val onOpen: (Long) -> Unit = {},
    val onNew: (ContentFormat) -> Unit = {},
    val onIdea: (String, ContentFormat) -> Unit = { _, _ -> },
    val onTopic: (StudyTopic, String) -> Unit = { _, _ -> },
    val onAdvance: (ContentPiece) -> Unit = {},
    val onGoal: (Int) -> Unit = {},
)

@Composable
fun CreateScreen(onOpen: (Long) -> Unit, onNew: (ContentFormat) -> Unit, viewModel: CreateViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    CreateContent(ui, CreateActions(onOpen, onNew, viewModel::addIdea, viewModel::addTopic, viewModel::advance, viewModel::setGoal))
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CreateContent(ui: CreateUi, actions: CreateActions) {
    val scheme = MaterialTheme.colorScheme
    var filter by rememberSaveable { mutableStateOf<ContentStage?>(null) }
    var format by rememberSaveable { mutableStateOf(ContentFormat.SHORT) }
    LazyColumn(
        Modifier.fillMaxSize().consoleGround(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Caption(stringResource(R.string.create_caption), Modifier.weight(1f), color = scheme.primary, live = ui.due.isNotEmpty())
                KeyButton(Icons.Filled.Add, stringResource(R.string.create_new), onClick = { actions.onNew(format) }, tint = scheme.primary)
            }
        }
        item {
            Text(
                stringResource(R.string.create_title),
                style = MaterialTheme.typography.displaySmall,
                color = scheme.onBackground,
                modifier = Modifier.enterAnimated(0),
            )
        }
        item { WeekPanel(ui, actions.onGoal, Modifier.enterAnimated(1)) }
        item { IdeaCapture(format, { format = it }, actions.onIdea, Modifier.enterAnimated(2)) }
        if (ui.due.isNotEmpty()) {
            item { Caption(stringResource(R.string.create_due_caption), color = AssistantColors.Signal, live = true) }
            items(ui.due, key = { "due-${it.id}" }) { p -> PieceRow(p, ui, actions) }
        }
        if (ui.topics.isNotEmpty()) {
            item { TopicsRow(ui.topics, actions.onTopic) }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionKey(stringResource(R.string.create_all, ui.pieces.size), filter == null, { filter = null })
                ContentStage.entries.forEach { s ->
                    val n = ui.byStage[s].orEmpty().size
                    if (n > 0 || filter == s) OptionKey(stringResource(stageLabel(s)) + " " + n, filter == s, { filter = s })
                }
            }
        }
        val shown =
            filter?.let { ui.byStage[it].orEmpty() }
                ?: ui.pieces.filter { it.stage != ContentStage.POSTED } + ui.byStage[ContentStage.POSTED].orEmpty().take(RECENT_POSTED)
        if (ui.loaded && shown.isEmpty()) {
            item { Text(stringResource(R.string.create_empty), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant) }
        }
        items(shown, key = { it.id }) { p -> PieceRow(p, ui, actions) }
    }
}

@Composable
private fun WeekPanel(ui: CreateUi, onGoal: (Int) -> Unit, modifier: Modifier = Modifier) {
    val w = ui.week
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
        Dial(
            progress = if (w.goal > 0) w.posted.toFloat() / w.goal else 0f,
            readout = "${w.posted}/${w.goal}",
            caption = stringResource(R.string.create_week_caption),
            description = stringResource(R.string.create_week_desc, w.posted, w.goal),
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ReadoutTile(stringResource(R.string.create_streak), w.streakWeeks.toString(), Modifier.weight(1f))
                ReadoutTile(stringResource(R.string.create_scheduled), w.scheduled.toString(), Modifier.weight(1f))
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Caption(stringResource(R.string.create_goal), Modifier.weight(1f))
                PillButton("−", { onGoal(w.goal - 1) }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
                Text(w.goal.toString(), style = inlineReadout(), color = MaterialTheme.colorScheme.onBackground)
                PillButton("+", { onGoal(w.goal + 1) }, container = MaterialTheme.colorScheme.surfaceVariant, content = MaterialTheme.colorScheme.onSurface)
            }
            if (w.freeDays.isNotEmpty()) {
                Caption(stringResource(R.string.create_free_days, w.freeDays.joinToString(" · ") { formatShortDate(it) }))
            }
        }
    }
}

/** Catch an idea in a few words before it is gone. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun IdeaCapture(format: ContentFormat, onFormat: (ContentFormat) -> Unit, onIdea: (String, ContentFormat) -> Unit, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var text by rememberSaveable { mutableStateOf("") }
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.weight(1f).heightIn(min = 48.dp).recessedWell(RoundedCornerShape(16.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
                if (text.isEmpty()) Text(stringResource(R.string.create_idea_hint), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                BasicTextField(
                    value = text,
                    onValueChange = { text = it.take(ScriptRules.SECTION_MAX) },
                    textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                    cursorBrush = SolidColor(AssistantColors.Signal),
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            PillButton(stringResource(R.string.create_idea_save), {
                onIdea(text, format)
                text = ""
            }, container = if (text.isBlank()) scheme.surfaceVariant else AssistantColors.Signal, content = if (text.isBlank()) scheme.onSurfaceVariant else AssistantColors.Ground)
        }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ContentFormat.entries.forEach { f -> OptionKey(stringResource(formatLabel(f)), f == format, { onFormat(f) }) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TopicsRow(topics: List<StudyTopic>, onTopic: (StudyTopic, String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Caption(stringResource(R.string.create_topics_caption))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            topics.forEach { t ->
                val title = stringResource(R.string.create_topic_title, t.subject)
                PillButton(
                    "+ " + t.subject,
                    { onTopic(t, title) },
                    container = MaterialTheme.colorScheme.surfaceVariant,
                    content = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/** One piece as a plain row on the ground: what it is, when it goes out, and the key that moves it on. */
@Composable
private fun PieceRow(p: ContentPiece, ui: CreateUi, actions: CreateActions) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val late = p.publishOn != null && p.publishOn.isBefore(ui.today) && p.stage != ContentStage.POSTED
    val next = ScriptRules.next(p.format, p.stage)
    Row(
        Modifier.fillMaxWidth().pressScale(interaction)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button) { actions.onOpen(p.id) }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, color = scheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val secs = if (p.format.spoken) ScriptRules.seconds(p.sections) else 0
            val parts = listOfNotNull(
                stringResource(formatLabel(p.format)),
                stringResource(stageLabel(p.stage)),
                secs.takeIf { it > 0 }?.let(::clock),
                (p.postedOn ?: p.publishOn)?.let(::formatShortDate),
            )
            Caption(parts.joinToString(" · "), color = if (late) AssistantColors.Signal else scheme.onSurfaceVariant)
        }
        if (next != null) {
            PillButton(
                stringResource(stageLabel(next)),
                { actions.onAdvance(p) },
                container = if (next == ContentStage.POSTED) AssistantColors.Signal else scheme.surfaceVariant,
                content = if (next == ContentStage.POSTED) AssistantColors.Ground else scheme.onSurface,
            )
        }
    }
}

private const val RECENT_POSTED = 5

/** For the Today screen: what goes out today and how the week stands, in one line each. */
@Composable
fun CreateTodayPanel(onOpen: () -> Unit, viewModel: CreateViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    if (!ui.loaded || ui.pieces.isEmpty()) return
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    val next = ContentPlan.dueToday(ui.pieces, ui.today).firstOrNull()
        ?: ui.pieces.filter { it.stage != ContentStage.POSTED && it.publishOn != null && !it.publishOn.isBefore(ui.today) }.minByOrNull { it.publishOn!! }
    Column(
        Modifier.fillMaxWidth().pressScale(interaction).clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onOpen),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Caption(stringResource(R.string.create_today_caption, ui.week.posted, ui.week.goal), color = scheme.primary, live = ui.due.isNotEmpty())
        Text(
            next?.let { stringResource(R.string.create_today_next, it.title, formatShortDate(it.publishOn!!)) }
                ?: stringResource(R.string.create_today_none, ui.byStage[ContentStage.IDEA].orEmpty().size),
            style = MaterialTheme.typography.titleMedium,
            color = scheme.onBackground,
        )
    }
}
