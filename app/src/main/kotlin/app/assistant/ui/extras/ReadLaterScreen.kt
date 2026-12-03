package app.assistant.ui.extras

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import app.assistant.R
import app.assistant.domain.engine.reading.ReadItem
import app.assistant.domain.engine.reading.ReadLaterRules
import app.assistant.domain.port.PaperStore
import app.assistant.domain.port.TimeSource
import app.assistant.ui.designsystem.AssistantColors
import app.assistant.ui.designsystem.Caption
import app.assistant.ui.designsystem.CredPrimaryButton
import app.assistant.ui.designsystem.PillButton
import app.assistant.ui.designsystem.raisedPanel
import app.assistant.ui.life.LifeField
import app.assistant.ui.life.LifeSheet
import app.assistant.ui.life.OptionKey
import app.assistant.ui.study.formatShort
import app.assistant.ui.upkeep.EmptyText
import app.assistant.ui.upkeep.UpkeepFrame
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** Links the User saved to read later. The app never loads them; Open hands the link to the browser. */
@HiltViewModel
class ReadLaterViewModel @Inject constructor(private val store: PaperStore, private val time: TimeSource) : ViewModel() {
    val items: StateFlow<List<ReadItem>?> = store.readItems().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

    val today: LocalDate get() = time.today()

    fun add(url: String, title: String) {
        if (!ReadLaterRules.isWebLink(url)) return
        viewModelScope.launch { runCatching { store.saveRead(ReadItem(0, url, title.ifBlank { ReadLaterRules.hostOf(url) }, time.today(), null, "")) } }
    }

    fun setRead(id: Long, read: Boolean) {
        viewModelScope.launch { store.setRead(id, if (read) time.today() else null) }
    }

    fun delete(id: Long) {
        viewModelScope.launch { store.deleteRead(id) }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}

@Composable
fun ReadLaterScreen(onBack: () -> Unit, initialText: String = "", viewModel: ReadLaterViewModel = hiltViewModel()) {
    val list by viewModel.items.collectAsStateWithLifecycle()
    var adding by rememberSaveable { mutableStateOf(initialText.isNotBlank()) }
    var showRead by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val all = list.orEmpty()
    val shown = all.filter { it.unread != showRead }
    UpkeepFrame(stringResource(R.string.read_caption), stringResource(R.string.read_title), onBack, onAdd = { adding = true }) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OptionKey(stringResource(R.string.read_unread_n, all.count { it.unread }), !showRead, { showRead = false })
                OptionKey(stringResource(R.string.read_done_n, all.count { !it.unread }), showRead, { showRead = true })
            }
        }
        val stale = ReadLaterRules.staleCount(all, viewModel.today)
        if (!showRead && stale > 0) item { Caption(stringResource(R.string.read_stale, stale), color = AssistantColors.Signal) }
        if (list != null && shown.isEmpty()) item { EmptyText(stringResource(if (showRead) R.string.read_empty_done else R.string.read_empty)) }
        items(shown, key = { it.id }) { r ->
            ReadRow(
                r,
                onOpen = {
                    if (ReadLaterRules.isWebLink(r.url)) {
                        // No browser installed: nothing to open, so the tap does nothing.
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url)).addCategory(Intent.CATEGORY_BROWSABLE)) }
                    }
                },
                onToggle = { viewModel.setRead(r.id, r.unread) },
                onDelete = { viewModel.delete(r.id) },
            )
        }
    }
    if (adding) {
        AddLinkSheet(initialText, onDismiss = { adding = false }, onSave = viewModel::add)
    }
}

@Composable
private fun ReadRow(r: ReadItem, onOpen: () -> Unit, onToggle: () -> Unit, onDelete: () -> Unit) {
    Column(Modifier.fillMaxWidth().raisedPanel(MaterialTheme.shapes.large).padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(r.title, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onBackground, maxLines = 2)
        Caption(ReadLaterRules.hostOf(r.url) + " · " + formatShort(r.addedOn))
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PillButton(stringResource(R.string.read_open), onClick = onOpen)
            TextButton(onClick = onToggle) { Text(stringResource(if (r.unread) R.string.read_mark else R.string.read_unmark)) }
            TextButton(onClick = onDelete) { Text(stringResource(R.string.life_delete)) }
        }
    }
}

@Composable
private fun AddLinkSheet(initialText: String, onDismiss: () -> Unit, onSave: (String, String) -> Unit) {
    val first = ReadLaterRules.find(initialText)
    var link by rememberSaveable { mutableStateOf(first?.url ?: initialText.take(ReadLaterRules.MAX_URL)) }
    var title by rememberSaveable { mutableStateOf(first?.title.orEmpty()) }
    val found = ReadLaterRules.find(link)
    LifeSheet(stringResource(R.string.read_add), onDismiss) {
        LifeField(link, { link = it.take(ReadLaterRules.MAX_URL) }, stringResource(R.string.read_link))
        LifeField(title, { title = it.take(ReadLaterRules.MAX_TITLE) }, stringResource(R.string.read_name))
        if (link.isNotBlank() && found == null) Caption(stringResource(R.string.read_no_link), color = AssistantColors.Signal)
        CredPrimaryButton(stringResource(R.string.life_save), enabled = found != null, onClick = {
            found?.let { onSave(it.url, title.ifBlank { it.title }) }
            onDismiss()
        })
    }
}
