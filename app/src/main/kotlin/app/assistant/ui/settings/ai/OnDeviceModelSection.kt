package app.assistant.ui.settings.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import app.assistant.domain.port.OnDeviceBlocker
import app.assistant.domain.port.OnDeviceModelInfo
import app.assistant.domain.port.OnDeviceModelState
import app.assistant.domain.port.OnDeviceModels
import app.assistant.ui.designsystem.CredCard
import app.assistant.ui.designsystem.SectionHeader
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

@HiltViewModel
class OnDeviceModelViewModel @Inject constructor(private val models: OnDeviceModels) : ViewModel() {
    val catalog: List<OnDeviceModelInfo> = models.catalog
    val state: StateFlow<OnDeviceModelState> = models.state().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), OnDeviceModelState.NotDownloaded)

    fun download(id: String, wifiOnly: Boolean) = models.download(id, wifiOnly)

    fun cancel() = models.cancelDownload()

    fun delete() = models.delete()

    private companion object {
        const val STOP_MS = 5_000L
    }
}

/** Settings › AI › On this phone: download, progress, ready, delete. */
@Composable
fun OnDeviceModelSection(viewModel: OnDeviceModelViewModel = hiltViewModel()) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    var wifiOnly by rememberSaveable { mutableStateOf(true) }
    SectionHeader(stringResource(R.string.ondevice_header))
    CredCard {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            when (val s = state) {
                is OnDeviceModelState.Unsupported -> Text(stringResource(blockerText(s.blocker)), style = MaterialTheme.typography.bodyMedium)
                is OnDeviceModelState.Ready -> {
                    val name = viewModel.catalog.firstOrNull { it.id == s.modelId }?.name.orEmpty()
                    Text(stringResource(R.string.ondevice_ready, name), style = MaterialTheme.typography.titleSmall)
                    Text(stringResource(R.string.ondevice_ready_body), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = viewModel::delete) { Text(stringResource(R.string.ondevice_delete), color = MaterialTheme.colorScheme.error) }
                    OtherModels(viewModel, current = s.modelId, wifiOnly = wifiOnly)
                }
                is OnDeviceModelState.Downloading -> {
                    val name = viewModel.catalog.firstOrNull { it.id == s.modelId }?.name.orEmpty()
                    Text(stringResource(R.string.ondevice_downloading, name, s.percent), style = MaterialTheme.typography.titleSmall)
                    LinearProgressIndicator(progress = { s.percent / FULL }, modifier = Modifier.fillMaxWidth())
                    Text(stringResource(R.string.ondevice_downloading_body), style = MaterialTheme.typography.bodySmall)
                    TextButton(onClick = viewModel::cancel) { Text(stringResource(R.string.ondevice_cancel)) }
                }
                OnDeviceModelState.NotDownloaded, is OnDeviceModelState.Failed -> {
                    if (s is OnDeviceModelState.Failed) {
                        Text(stringResource(R.string.ondevice_failed), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                    }
                    Text(stringResource(R.string.ondevice_explain), style = MaterialTheme.typography.bodyMedium)
                    WifiRow(wifiOnly) { wifiOnly = it }
                    viewModel.catalog.forEach { m -> ModelRow(m, onDownload = { viewModel.download(m.id, wifiOnly) }) }
                }
            }
        }
    }
}

@Composable
private fun OtherModels(viewModel: OnDeviceModelViewModel, current: String, wifiOnly: Boolean) {
    viewModel.catalog.filter { it.id != current }.forEach { m -> ModelRow(m, onDownload = { viewModel.download(m.id, wifiOnly) }, switch = true) }
}

@Composable
private fun WifiRow(on: Boolean, onChange: (Boolean) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(R.string.ondevice_wifi_only), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = on, onCheckedChange = onChange)
    }
}

@Composable
private fun ModelRow(m: OnDeviceModelInfo, onDownload: () -> Unit, switch: Boolean = false) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            m.name + if (m.recommended) " · " + stringResource(R.string.ondevice_recommended) else "",
            style = MaterialTheme.typography.titleSmall,
        )
        Text(stringResource(R.string.ondevice_model_size, m.sizeMb, (m.minRamMb + MB_PER_GB - 1) / MB_PER_GB), style = MaterialTheme.typography.bodySmall)
        if (m.recommended && !switch) {
            Button(onClick = onDownload) { Text(stringResource(R.string.ondevice_download)) }
        } else {
            OutlinedButton(onClick = onDownload) { Text(stringResource(if (switch) R.string.ondevice_switch else R.string.ondevice_download)) }
        }
    }
}

private fun blockerText(b: OnDeviceBlocker): Int = when (b) {
    OnDeviceBlocker.NOT_ARM64 -> R.string.ondevice_no_arm64
    OnDeviceBlocker.CPU_TOO_OLD -> R.string.ondevice_cpu_old
    OnDeviceBlocker.NOT_ENOUGH_MEMORY -> R.string.ondevice_low_ram
    OnDeviceBlocker.ENGINE_MISSING -> R.string.ondevice_engine_missing
}

private const val FULL = 100f
private const val MB_PER_GB = 1024
