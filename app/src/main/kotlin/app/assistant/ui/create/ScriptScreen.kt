package app.assistant.ui.create

import android.content.Intent
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.assistant.R
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.Framework
import app.assistant.domain.engine.create.Platform
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.ui.common.formatShortDate
import app.assistant.ui.designsystem.ApexIcons
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.designsystem.pressScale
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.OptionKey
import java.time.LocalDate

/** What the editor can do; apart from the view model so the screenshot test can drive it. */
data class ScriptActions(
    val onBack: () -> Unit = {},
    val onTitle: (String) -> Unit = {},
    val onSection: (Int, String) -> Unit = { _, _ -> },
    val onAddPart: () -> Unit = {},
    val onRemovePart: (Int) -> Unit = {},
    val onFramework: (Framework) -> Unit = {},
    val onFormat: (ContentFormat) -> Unit = {},
    val onPlatform: (Platform) -> Unit = {},
    val onStage: (ContentStage) -> Unit = {},
    val onPublishOn: (LocalDate?) -> Unit = {},
    val onNotes: (String) -> Unit = {},
    val onTopic: (StudyTopic?) -> Unit = {},
    val onPrompter: () -> Unit = {},
    val onShare: () -> Unit = {},
    val onAskHooks: () -> Unit = {},
    val onDelete: () -> Unit = {},
)

@Composable
fun ScriptScreen(
    onBack: () -> Unit,
    onPrompter: (Long) -> Unit,
    onAsk: (String) -> Unit,
    viewModel: ScriptViewModel = androidx.hilt.navigation.compose.hiltViewModel(),
) {
    val draft by viewModel.draft.collectAsStateWithLifecycle()
    val subjects by viewModel.subjects.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val p = draft ?: return
    val chooser = stringResource(R.string.create_share)
    val hookQuestion = stringResource(R.string.create_ask_hooks_q, stringResource(formatLabel(p.format)), p.title.ifBlank { p.notes }.take(HOOK_TOPIC))
    ScriptContent(
        p,
        viewModel.today,
        subjects,
        ScriptActions(
            onBack = onBack,
            onTitle = viewModel::setTitle,
            onSection = viewModel::setSection,
            onAddPart = viewModel::addPart,
            onRemovePart = viewModel::removePart,
            onFramework = viewModel::setFramework,
            onFormat = viewModel::setFormat,
            onPlatform = viewModel::setPlatform,
            onStage = viewModel::setStage,
            onPublishOn = viewModel::setPublishOn,
            onNotes = viewModel::setNotes,
            onTopic = viewModel::setTopic,
            onPrompter = { if (p.id > 0) onPrompter(p.id) },
            onShare = {
                // The creator's own export: the script goes only where they choose to send it.
                val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, ScriptRules.plainText(p))
                runCatching { context.startActivity(Intent.createChooser(send, chooser).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
            },
            onAskHooks = { onAsk(hookQuestion) },
            onDelete = {
                viewModel.delete()
                onBack()
            },
        ),
    )
}

/**
 * The writing screen: title, framework and the parts to fill in, with the running time at the top.
 * Format, stage, date and notes sit behind the details key; the rest behind the menu.
 */
@Composable
fun ScriptContent(p: ContentPiece, today: LocalDate, subjects: List<StudyTopic>, actions: ScriptActions) {
    val scheme = MaterialTheme.colorScheme
    var details by rememberSaveable { mutableStateOf(false) }
    var picking by rememberSaveable { mutableStateOf(false) }
    val check = ScriptRules.checks(p).firstOrNull()
    val fw = p.framework
    LazyColumn(
        Modifier.fillMaxSize().consoleGround().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { TopRow(p, actions) { details = true } }
        item {
            Box(Modifier.enterAnimated(0)) {
                if (p.title.isEmpty()) {
                    Text(
                        stringResource(R.string.create_title_hint),
                        style = MaterialTheme.typography.headlineMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
                BasicTextField(
                    value = p.title,
                    onValueChange = actions.onTitle,
                    textStyle = MaterialTheme.typography.headlineMedium.copy(color = scheme.onBackground),
                    cursorBrush = SolidColor(AssistantColors.Signal),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
        if (fw == null) {
            // An idea with no script yet: choosing how to think it through is the first step.
            item { Caption(stringResource(R.string.create_pick_framework), color = scheme.primary) }
            items(Framework.entries, key = { it.name }) { f -> FrameworkCard(f, false) { actions.onFramework(f) } }
        } else {
            item { FrameworkLine(fw) { picking = true } }
            if (check != null) {
                item { Text(stringResource(checkLabel(check)), style = MaterialTheme.typography.bodyMedium, color = AssistantColors.Signal) }
            }
            itemsIndexed(p.sections, key = { i, s -> "$i-${s.kind}" }) { i, _ -> SectionField(i, p, actions) }
            fw.more?.let { more ->
                item {
                    PillButton(
                        stringResource(R.string.create_add_part, stringResource(sectionLabel(more))),
                        actions.onAddPart,
                        container = scheme.surfaceVariant,
                        content = scheme.onSurface,
                    )
                }
            }
        }
    }
    if (details) DetailsSheet(p, today, subjects, actions) { details = false }
    if (picking && fw != null) {
        LifeSheet(stringResource(R.string.create_framework), { picking = false }) {
            Framework.entries.forEach { f ->
                FrameworkCard(f, f == fw) {
                    actions.onFramework(f)
                    picking = false
                }
            }
        }
    }
}

@Composable
private fun TopRow(p: ContentPiece, actions: ScriptActions, onDetails: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    var menu by remember { mutableStateOf(false) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = actions.onBack)
        Column(Modifier.weight(1f).padding(start = 6.dp)) {
            Caption(stringResource(formatLabel(p.format)) + " · " + stringResource(stageLabel(p.stage)), color = scheme.primary)
            val target = ScriptRules.target(p.format)
            if (p.format.spoken && p.framework != null) {
                val secs = ScriptRules.seconds(p.sections)
                val over = target != null && secs > target.last
                Text(
                    clock(secs) + (target?.let { " / " + clock(it.last) } ?: ""),
                    style = inlineReadout(),
                    color = if (over) AssistantColors.Signal else scheme.onBackground,
                )
            }
        }
        KeyButton(ApexIcons.Settings, stringResource(R.string.create_details), onClick = onDetails)
        Box {
            KeyButton(Icons.Filled.MoreVert, stringResource(R.string.create_more), onClick = { menu = true })
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }, containerColor = AssistantColors.PanelTop) {
                if (p.format.spoken && p.id > 0) {
                    MenuItem(stringResource(R.string.create_prompter)) {
                        menu = false
                        actions.onPrompter()
                    }
                }
                MenuItem(stringResource(R.string.create_ask_hooks)) {
                    menu = false
                    actions.onAskHooks()
                }
                MenuItem(stringResource(R.string.create_share)) {
                    menu = false
                    actions.onShare()
                }
                MenuItem(stringResource(R.string.life_delete), scheme.error) {
                    menu = false
                    actions.onDelete()
                }
            }
        }
    }
}

@Composable
private fun MenuItem(text: String, color: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text, color = color) }, onClick = onClick)
}

@Composable
private fun FrameworkLine(f: Framework, onClick: () -> Unit) {
    val interaction = remember { MutableInteractionSource() }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp).pressScale(interaction)
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Caption(stringResource(R.string.create_framework), Modifier.weight(1f))
        Text(stringResource(frameworkLabel(f)) + "  ›", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
    }
}

/** A framework to choose: its name, when to use it, and its parts in order. */
@Composable
private fun FrameworkCard(f: Framework, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = MaterialTheme.shapes.medium
    Column(
        Modifier.fillMaxWidth().padding(vertical = 4.dp).pressScale(interaction)
            .let { if (selected) it.raisedPanel(shape, elevation = 6.dp) else it.recessedWell(shape) }
            .clickable(interactionSource = interaction, indication = ripple(), role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(stringResource(frameworkLabel(f)), style = MaterialTheme.typography.titleMedium, color = if (selected) scheme.primary else scheme.onBackground)
        Text(stringResource(frameworkUse(f)), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        val parts = f.parts.distinct().map { stringResource(sectionLabel(it)) }
        Text(parts.joinToString(" → ").uppercase(), style = app.assistant.ui.designsystem.AssistantType.Caption, color = scheme.onSurfaceVariant)
    }
}

@Composable
private fun SectionField(index: Int, p: ContentPiece, actions: ScriptActions) {
    val scheme = MaterialTheme.colorScheme
    val s = p.sections[index]
    val same = p.sections.count { it.kind == s.kind }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val n = p.sections.take(index + 1).count { it.kind == s.kind }
            Caption(
                stringResource(sectionLabel(s.kind)) + if (same > 1) " $n" else "",
                Modifier.weight(1f),
                color = if (s.kind.opens) scheme.primary else scheme.onSurfaceVariant,
            )
            if (p.format.spoken && s.kind.spoken && s.text.isNotBlank()) Caption(clock(ScriptRules.seconds(listOf(s))))
            if (same > 1 && s.kind == p.framework?.more) {
                IconButton(onClick = { actions.onRemovePart(index) }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.create_remove_part), tint = scheme.onSurfaceVariant)
                }
            }
        }
        WellField(s.text, stringResource(sectionHint(s.kind)), { actions.onSection(index, it) }, MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun WellField(value: String, hint: String, onChange: (String) -> Unit, style: TextStyle) {
    val scheme = MaterialTheme.colorScheme
    Box(Modifier.fillMaxWidth().heightIn(min = 52.dp).recessedWell(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
        if (value.isEmpty()) Text(hint, style = style, color = scheme.onSurfaceVariant)
        BasicTextField(
            value,
            onChange,
            textStyle = style.copy(color = scheme.onSurface),
            cursorBrush = SolidColor(AssistantColors.Signal),
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Everything about the piece that is not the script itself. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailsSheet(p: ContentPiece, today: LocalDate, subjects: List<StudyTopic>, actions: ScriptActions, onDismiss: () -> Unit) {
    LifeSheet(stringResource(R.string.create_details), onDismiss) {
        Group(stringResource(R.string.create_format)) {
            ContentFormat.entries.forEach { f -> OptionKey(stringResource(formatLabel(f)), f == p.format, { actions.onFormat(f) }) }
        }
        Group(stringResource(R.string.create_stage)) {
            ScriptRules.stages(p.format).forEach { s -> OptionKey(stringResource(stageLabel(s)), s == p.stage, { actions.onStage(s) }) }
        }
        Group(stringResource(R.string.create_publish) + " · " + (p.publishOn?.let(::formatShortDate) ?: "—")) {
            (0L..6L).forEach { d ->
                val day = today.plusDays(d)
                val label = when (d) {
                    0L -> stringResource(R.string.date_when_today)
                    1L -> stringResource(R.string.date_when_tomorrow)
                    else -> formatShortDate(day)
                }
                OptionKey(label, p.publishOn == day, { actions.onPublishOn(if (p.publishOn == day) null else day) })
            }
        }
        Group(stringResource(R.string.create_platform)) {
            Platform.entries.forEach { pf -> OptionKey(stringResource(platformLabel(pf)), pf == p.platform, { actions.onPlatform(pf) }) }
        }
        if (p.format == ContentFormat.EXAM && subjects.isNotEmpty()) {
            Group(stringResource(R.string.create_exam_topic)) {
                subjects.forEach { t ->
                    val on = t.subject.equals(p.subject, ignoreCase = true)
                    OptionKey(t.subject, on, { actions.onTopic(if (on) null else t) })
                }
            }
        }
        Caption(stringResource(R.string.create_notes))
        WellField(p.notes, stringResource(R.string.create_notes_hint), actions.onNotes, MaterialTheme.typography.bodyLarge)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColumnScope.Group(title: String, content: @Composable () -> Unit) {
    Caption(title, Modifier.padding(top = 8.dp))
    FlowRow(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }
}

private const val HOOK_TOPIC = 200
