package app.assistant.ui.companion

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.assistant.R
import app.assistant.domain.engine.companion.Channel
import app.assistant.domain.engine.companion.PostKind
import app.assistant.domain.engine.companion.ThreadPost
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.designsystem.recessedWell
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.NotifyToggle

/** What the User can do with a post in the Apex thread. */
data class ThreadActions(
    val onOpen: (String) -> Unit = {},
    val onDone: (Long) -> Unit = {},
    val onSnooze: (Long) -> Unit = {},
    val onDismiss: (Long) -> Unit = {},
)

/** One message from Apex: a raised bubble on the left, with keys under it. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ThreadPostCard(post: ThreadPost, actions: ThreadActions, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val live = post.kind == PostKind.DECISION || post.kind == PostKind.DRAFT
    Column(
        modifier.fillMaxWidth().padding(end = 32.dp).raisedPanel(RoundedCornerShape(20.dp, 20.dp, 20.dp, 6.dp), elevation = 8.dp)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Caption(stringResource(R.string.companion_caption), color = if (live) AssistantColors.Signal else scheme.onSurfaceVariant, live = live)
        Text(post.title, style = MaterialTheme.typography.titleMedium, color = scheme.onSurface)
        if (post.body.isNotBlank()) Text(post.body, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        post.draft?.let { DraftCard(it.to, it.text, Channel.ANY) }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (post.route != null && post.draft == null) {
                PillButton(stringResource(R.string.companion_open), {
                    actions.onOpen(post.route)
                }, container = AssistantColors.Signal, content = AssistantColors.Ground)
            }
            if (post.kind !=
                PostKind.BRIEF
            ) {
                PillButton(stringResource(R.string.companion_done), {
                    actions.onDone(post.id)
                }, container = scheme.surfaceVariant, content = scheme.onSurface)
            }
            if (post.kind !=
                PostKind.BRIEF
            ) {
                PillButton(stringResource(R.string.companion_snooze), {
                    actions.onSnooze(post.id)
                }, container = scheme.surfaceVariant, content = scheme.onSurface)
            }
            PillButton(stringResource(R.string.companion_dismiss), {
                actions.onDismiss(post.id)
            }, container = scheme.surfaceVariant, content = scheme.onSurfaceVariant)
        }
    }
}

/**
 * A prepared message the User can edit and hand to WhatsApp, SMS, email or any app. Apex never
 * sends it: the other app opens with the text filled in and the User taps Send there.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DraftCard(to: String, initial: String, preferred: Channel, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val context = LocalContext.current
    var text by rememberSaveable(to, initial) { mutableStateOf(initial) }
    var failed by rememberSaveable { mutableStateOf(false) }
    val chooser = stringResource(R.string.send_other)
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Caption(stringResource(R.string.draft_to, to))
        Box(Modifier.fillMaxWidth().recessedWell(RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp)) {
            BasicTextField(
                value = text,
                onValueChange = { text = it.take(app.assistant.domain.engine.companion.MessageCommand.MAX_TEXT) },
                textStyle = MaterialTheme.typography.bodyLarge.copy(color = scheme.onSurface),
                cursorBrush = SolidColor(AssistantColors.Signal),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CHANNELS.forEach { (channel, label) ->
                val main = channel == preferred || (preferred == Channel.ANY && channel == Channel.WHATSAPP)
                PillButton(
                    stringResource(label),
                    { failed = !MessageHandoff.open(context, channel, text, chooser) },
                    container = if (main) AssistantColors.Signal else scheme.surfaceVariant,
                    content = if (main) AssistantColors.Ground else scheme.onSurface,
                )
            }
        }
        Text(
            stringResource(if (failed) R.string.send_no_app else R.string.draft_hint),
            style = MaterialTheme.typography.bodySmall,
            color = if (failed) scheme.error else scheme.onSurfaceVariant,
        )
    }
}

private val CHANNELS = listOf(
    Channel.WHATSAPP to R.string.send_whatsapp,
    Channel.SMS to R.string.send_sms,
    Channel.EMAIL to R.string.send_email,
    Channel.ANY to R.string.send_other,
)

/** The two switches of the companion. */
@Composable
fun CompanionSettingsSheet(notifyOn: Boolean, draftsOn: Boolean, onNotify: (Boolean) -> Unit, onDrafts: (Boolean) -> Unit, onDismiss: () -> Unit) {
    LifeSheet(stringResource(R.string.companion_settings), onDismiss) {
        NotifyToggle(notifyOn, stringResource(R.string.companion_notify_title), stringResource(R.string.companion_notify_reason), onNotify)
        NotifyToggle(draftsOn, stringResource(R.string.companion_drafts_title), stringResource(R.string.companion_drafts_reason), onDrafts)
    }
}
