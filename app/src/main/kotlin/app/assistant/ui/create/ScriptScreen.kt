package app.assistant.ui.create

import android.content.Intent
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.assistant.R
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.Platform
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.domain.engine.create.SectionKind
import app.assistant.ui.common.formatShortDate
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.KeyButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.ReadoutTile
import app.assistant.ui.designsystem.consoleGround
import app.assistant.ui.designsystem.enterAnimated
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.OptionKey
import java.time.LocalDate

/** What the editor can do; apart from the view model so the screenshot test can drive it. */
data class ScriptActions(
    val onBack: () -> Unit = {},
    val onTitle: (String) -> Unit = {},
    val onSection: (Int, String) -> Unit = { _, _ -> },
    val onAddSection: (SectionKind) -> Unit = {},
    val onRemoveSection: (Int) -> Unit = {},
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
    val hookQuestion =
        stringResource(R.string.create_ask_hooks_q, stringResource(formatLabel(p.format)).lowercase(), p.title.ifBlank { p.notes }.take(HOOK_TOPIC))
    ScriptContent(
        p,
        viewModel.today,
        subjects,
        ScriptActions(
            onBack = onBack,
            onTitle = viewModel::setTitle,
            onSection = viewModel::setSection,
            onAddSection = viewModel::addSection,
            onRemoveSection = viewModel::removeSection,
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
@Suppress("CyclomaticComplexMethod") // one item per part of the editor
fun ScriptContent(p: ContentPiece, today: LocalDate, subjects: List<StudyTopic>, actions: ScriptActions) {
    val scheme = MaterialTheme.colorScheme
    val seconds = ScriptRules.seconds(p.sections)
    val words = p.sections.filter { it.kind != SectionKind.CAPTION }.sumOf { ScriptRules.words(it.text) }
    val checks = ScriptRules.checks(p)
    LazyColumn(
        Modifier.fillMaxSize().consoleGround().imePadding(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 40.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                KeyButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.back), onClick = actions.onBack)
                Caption(stringResource(formatLabel(p.format)), Modifier.padding(start = 6.dp).weight(1f), color = scheme.primary)
                if (p.format.spoken &&
                    p.id > 0
                ) {
                    KeyButton(Icons.Filled.PlayArrow, stringResource(R.string.create_prompter), onClick = actions.onPrompter, tint = scheme.primary)
                }
                KeyButton(Icons.Filled.Share, stringResource(R.string.create_share), onClick = actions.onShare)
            }
        }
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
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ContentFormat.entries.forEach { f -> OptionKey(stringResource(formatLabel(f)), f == p.format, { actions.onFormat(f) }) }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ScriptRules.stages(p.format).forEach { s -> OptionKey(stringResource(stageLabel(s)), s == p.stage, { actions.onStage(s) }) }
            }
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (p.format.spoken) {
                    val target = ScriptRules.target(p.format)
                    ReadoutTile(
                        stringResource(R.string.create_runtime),
                        clock(seconds),
                        Modifier.weight(1f),
                        note = target?.let { stringResource(R.string.create_target, clock(it.first), clock(it.last)) },
                    )
                }
                ReadoutTile(stringResource(R.string.create_words), words.toString(), Modifier.weight(1f))
            }
        }
        if (checks.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    checks.forEach { c ->
                        Text("• " + stringResource(checkLabel(c)), style = MaterialTheme.typography.bodyMedium, color = AssistantColors.Signal)
                    }
                }
            }
        }
        itemsIndexed(p.sections, key = { i, s -> "$i-${s.kind}" }) { i, s ->
            SectionField(i, p, s.kind, s.text, actions)
        }
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                addable(p.format).forEach { k ->
                    PillButton("+ " + stringResource(sectionLabel(k)), {
                        actions.onAddSection(k)
                    }, container = scheme.surfaceVariant, content = scheme.onSurface)
                }
                PillButton(stringResource(R.string.create_ask_hooks), actions.onAskHooks, container = scheme.surfaceVariant, content = scheme.primary)
            }
        }
        item { PublishRow(p, today, actions) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Platform.entries.forEach { pf -> OptionKey(stringResource(platformLabel(pf)), pf == p.platform, { actions.onPlatform(pf) }) }
            }
        }
        if (p.format == ContentFormat.STUDY && subjects.isNotEmpty()) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Caption(stringResource(R.string.create_exam_topic))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        subjects.forEach { t ->
                            val on = t.subject.equals(p.subject, ignoreCase = true)
                            OptionKey(t.subject, on, { actions.onTopic(if (on) null else t) })
                        }
                    }
                }
            }
        }
        item {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Caption(stringResource(R.string.create_notes))
                WellField(p.notes, stringResource(R.string.create_notes_hint), actions.onNotes, MaterialTheme.typography.bodyLarge)
            }
        }
        item {
            TextButton(onClick = actions.onDelete) { Text(stringResource(R.string.life_delete), color = scheme.error) }
        }
    }
}

@Composable
private fun SectionField(index: Int, p: ContentPiece, kind: SectionKind, text: String, actions: ScriptActions) {
    val scheme = MaterialTheme.colorScheme
    val canRemove = p.sections.count { it.kind == kind } > 1
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            val n = p.sections.take(index + 1).count { it.kind == kind }
            val label = stringResource(sectionLabel(kind)) + if (p.sections.count { it.kind == kind } > 1) " $n" else ""
            Caption(label, Modifier.weight(1f), color = if (kind == SectionKind.HOOK) scheme.primary else scheme.onSurfaceVariant)
            val words = ScriptRules.words(text)
            if (words > 0) {
                val value = if (p.format.spoken && kind != SectionKind.CAPTION) clock(ScriptRules.seconds(listOf(p.sections[index]))) else words.toString()
                Caption(value)
            }
            if (canRemove) {
                IconButton(onClick = { actions.onRemoveSection(index) }) {
                    Icon(Icons.Filled.Close, stringResource(R.string.create_remove_part), tint = scheme.onSurfaceVariant)
                }
            }
        }
        WellField(text, stringResource(sectionHint(kind)), { actions.onSection(index, it) }, MaterialTheme.typography.bodyLarge)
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PublishRow(p: ContentPiece, today: LocalDate, actions: ScriptActions) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Caption(stringResource(R.string.create_publish), Modifier.weight(1f))
            Text(
                p.publishOn?.let(::formatShortDate) ?: "—",
                style = inlineReadout(),
                color = if (p.publishOn !=
                    null
                ) {
                    scheme.onBackground
                } else {
                    scheme.onSurfaceVariant
                },
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(0L to R.string.date_when_today, 1L to R.string.date_when_tomorrow).forEach { (d, label) ->
                OptionKey(stringResource(label), p.publishOn == today.plusDays(d), { actions.onPublishOn(today.plusDays(d)) })
            }
            // The next few days by date, so a week can be planned without a calendar dialog.
            (2L..6L).forEach { d ->
                val day = today.plusDays(d)
                OptionKey(formatShortDate(day), p.publishOn == day, { actions.onPublishOn(day) })
            }
            if (p.publishOn != null) OptionKey(stringResource(R.string.create_clear_date), false, { actions.onPublishOn(null) })
        }
    }
}

/** Parts a creator usually adds more of, per format. */
private fun addable(f: ContentFormat): List<SectionKind> = when (f) {
    ContentFormat.SHORT -> listOf(SectionKind.POINT, SectionKind.STORY)
    ContentFormat.LONG -> listOf(SectionKind.CHAPTER, SectionKind.STORY)
    ContentFormat.POST -> listOf(SectionKind.POINT)
    ContentFormat.CAROUSEL -> listOf(SectionKind.SLIDE)
    ContentFormat.STUDY -> listOf(SectionKind.EXAMPLE, SectionKind.QUIZ)
}

private const val HOOK_TOPIC = 200
