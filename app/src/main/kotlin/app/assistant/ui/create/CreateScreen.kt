package app.assistant.ui.create

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.assistant.R
import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentPlan
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.ui.common.formatShortDate
import app.assistant.ui.designsystem.ApexIcons
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.Dial
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.designsystem.pressScale
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.LifeSheet

/** What the Create tab can do; kept apart from the view model so the screenshot test can drive it. */
data class CreateActions(
    val onOpen: (Long) -> Unit = {},
    val onIdea: (String) -> Unit = {},
    val onTopic: (StudyTopic, String) -> Unit = { _, _ -> },
    val onAdvance: (ContentPiece) -> Unit = {},
    val onGoal: (Int) -> Unit = {},
    val onVoice: (() -> Unit)? = null,
)

@Composable
fun CreateScreen(onOpen: (Long) -> Unit, viewModel: CreateViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    val voice = app.assistant.ui.ask.rememberVoiceInput { heard -> heard.firstOrNull()?.let(viewModel::addIdea) }
    CreateContent(ui, CreateActions(onOpen, viewModel::addIdea, viewModel::addTopic, viewModel::advance, viewModel::setGoal, voice))
}

/**
 * The Create home: one box for ideas, the few pieces to work on next, and the ideas waiting.
 * Everything else lives inside a piece.
 */
@Composable
fun CreateContent(ui: CreateUi, actions: CreateActions) {
    val scheme = MaterialTheme.colorScheme
    var goalOpen by rememberSaveable { mutableStateOf(false) }
    var showPosted by rememberSaveable { mutableStateOf(false) }
    LazyColumn(
        Modifier.fillMaxSize().consoleGround(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.create_title),
                    style = MaterialTheme.typography.displaySmall,
                    color = scheme.onBackground,
                    modifier = Modifier.weight(1f).enterAnimated(0),
                )
                val w = ui.week
                Box(Modifier.clickable(role = Role.Button, onClickLabel = stringResource(R.string.create_goal)) { goalOpen = true }) {
                    Dial(
                        progress = if (w.goal > 0) w.posted.toFloat() / w.goal else 0f,
                        readout = "${w.posted}/${w.goal}",
                        caption = null,
                        size = 64.dp,
                        description = stringResource(R.string.create_week_desc, w.posted, w.goal),
                    )
                }
            }
        }
        item { IdeaBox(actions, Modifier.enterAnimated(1)) }
        ui.topic?.let { t ->
            item { TopicLine(t, actions.onTopic) }
        }
        if (ui.upNext.isNotEmpty()) {
            item { Caption(stringResource(R.string.create_up_next), color = scheme.primary, live = ui.due.isNotEmpty()) }
            items(ui.upNext, key = { "next-${it.id}" }) { p -> NextRow(p, ui, actions) }
        }
        item { Caption(stringResource(R.string.create_ideas, ui.ideas.size)) }
        if (ui.loaded && ui.ideas.isEmpty()) {
            item { Text(stringResource(R.string.create_ideas_empty), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant) }
        }
        items(ui.ideas, key = { "idea-${it.id}" }) { p -> IdeaRow(p, actions.onOpen) }
        if (ui.posted.isNotEmpty()) {
            item {
                TextButton(onClick = { showPosted = !showPosted }) {
                    Text(
                        stringResource(if (showPosted) R.string.create_posted_hide else R.string.create_posted_show, ui.posted.size),
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
            if (showPosted) items(ui.posted, key = { "posted-${it.id}" }) { p -> IdeaRow(p, actions.onOpen, p.postedOn?.let(::formatShortDate)) }
        }
    }
    if (goalOpen) GoalSheet(ui.week.goal, actions.onGoal) { goalOpen = false }
}

/** The one input on the screen: type or say an idea and it is saved. */
@Composable
private fun IdeaBox(actions: CreateActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    var text by rememberSaveable { mutableStateOf("") }
    val save = {
        actions.onIdea(text)
        text = ""
    }
    Row(
        modifier.fillMaxWidth().heightIn(min = 56.dp).recessedWell(RoundedCornerShape(18.dp)).padding(start = 16.dp, end = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.weight(1f).padding(vertical = 14.dp)) {
            if (text.isEmpty()) Text(stringResource(R.string.create_idea_hint), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(ScriptRules.SECTION_MAX) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(AssistantColors.Signal),
                maxLines = 4,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { if (text.isNotBlank()) save() }),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        if (text.isNotBlank()) {
            PillButton(stringResource(R.string.create_idea_save), save, container = AssistantColors.Signal, content = AssistantColors.Ground)
        } else if (actions.onVoice != null) {
            IconButton(onClick = actions.onVoice) { Icon(ApexIcons.Mic, stringResource(R.string.create_idea_voice), tint = scheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun TopicLine(t: StudyTopic, onTopic: (StudyTopic, String) -> Unit) {
    val title = stringResource(R.string.create_topic_title, t.subject)
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(Modifier.weight(1f)) {
            Caption(stringResource(R.string.create_topics_caption))
            Text(
                t.subject,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        PillButton(
            stringResource(R.string.create_topic_make),
            { onTopic(t, title) },
            container = MaterialTheme.colorScheme.surfaceVariant,
            content = MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** A piece on its way: what it is, when it goes out, and the one key that moves it on. */
@Composable
private fun NextRow(p: ContentPiece, ui: CreateUi, actions: CreateActions) {
    val scheme = MaterialTheme.colorScheme
    val next = ScriptRules.next(p.format, p.stage)
    val late = p.publishOn?.isBefore(ui.today) == true
    val whenText = when {
        p.publishOn == null -> stringResource(stageLabel(p.stage))
        late -> stringResource(R.string.create_late, formatShortDate(p.publishOn))
        p.publishOn == ui.today -> stringResource(R.string.create_post_today)
        else -> formatShortDate(p.publishOn)
    }
    TapRow(onClick = { actions.onOpen(p.id) }) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(p.title, style = MaterialTheme.typography.titleMedium, color = scheme.onBackground, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Caption(
                stringResource(formatLabel(p.format)) + " · " + whenText,
                color = if (late || p.publishOn == ui.today) AssistantColors.Signal else scheme.onSurfaceVariant,
            )
        }
        if (next != null) {
            val post = next == ContentStage.POSTED
            PillButton(
                stringResource(nextLabel(next)),
                { actions.onAdvance(p) },
                container = if (post) AssistantColors.Signal else scheme.surfaceVariant,
                content = if (post) AssistantColors.Ground else scheme.onSurface,
            )
        }
    }
}

@Composable
private fun IdeaRow(p: ContentPiece, onOpen: (Long) -> Unit, trailing: String? = null) {
    TapRow(onClick = { onOpen(p.id) }) {
        Text(
            p.title,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (trailing != null) Caption(trailing)
    }
}

@Composable
private fun TapRow(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).pressScale(interaction)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun GoalSheet(goal: Int, onGoal: (Int) -> Unit, onDismiss: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    LifeSheet(stringResource(R.string.create_goal), onDismiss) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            PillButton("−", { onGoal((goal - 1).coerceAtLeast(ContentPlan.GOAL_MIN)) }, container = scheme.surfaceVariant, content = scheme.onSurface)
            Text(stringResource(R.string.create_goal_value, goal), style = inlineReadout(), color = scheme.onBackground, modifier = Modifier.weight(1f))
            PillButton("+", { onGoal((goal + 1).coerceAtMost(ContentPlan.GOAL_MAX)) }, container = scheme.surfaceVariant, content = scheme.onSurface)
        }
    }
}

/** For the Today screen: what goes out next and how the week stands. */
@Composable
fun CreateTodayPanel(onOpen: () -> Unit, viewModel: CreateViewModel = androidx.hilt.navigation.compose.hiltViewModel()) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    if (!ui.loaded || ui.pieces.isEmpty()) return
    val scheme = MaterialTheme.colorScheme
    val next = ui.upNext.firstOrNull()
    TapRow(onClick = onOpen) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Caption(stringResource(R.string.create_today_caption, ui.week.posted, ui.week.goal), color = scheme.primary, live = ui.due.isNotEmpty())
            Text(
                next?.title ?: stringResource(R.string.create_today_none, ui.ideas.size),
                style = MaterialTheme.typography.titleMedium,
                color = scheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
