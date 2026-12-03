package app.assistant.data.ai

import app.assistant.domain.model.AiMode
import app.assistant.domain.model.AppSettings
import app.assistant.domain.port.OnDeviceModelInfo
import app.assistant.domain.port.OnDeviceModelState
import app.assistant.domain.port.OnDeviceModels
import app.assistant.testing.FakeSettingsStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

class OnDeviceModeTest {
    private class Models(var ready: Boolean) : OnDeviceModels {
        override val catalog: List<OnDeviceModelInfo> = emptyList()

        override fun state(): Flow<OnDeviceModelState> = flowOf(if (ready) OnDeviceModelState.Ready("m") else OnDeviceModelState.NotDownloaded)

        override fun isReady() = ready

        override fun download(modelId: String, wifiOnly: Boolean) = Unit

        override fun cancelDownload() = Unit

        override fun delete() = Unit
    }

    private fun config(mode: AiMode, ready: Boolean) = SettingsAiConfig(FakeSettingsStore(AppSettings(aiMode = mode)), { null }, Models(ready))

    @Test
    fun onDeviceIsTheDefault() {
        assertEquals(AiMode.ON_DEVICE, AppSettings().aiMode)
    }

    @Test
    fun onDeviceWithoutAModelBehavesLikeAiOff() = runBlocking {
        assertEquals(AiMode.NONE, config(AiMode.ON_DEVICE, ready = false).mode())
        assertEquals(AiMode.ON_DEVICE, config(AiMode.ON_DEVICE, ready = true).mode())
    }

    @Test
    fun otherModesAreUnchanged() = runBlocking {
        assertEquals(AiMode.CLOUD, config(AiMode.CLOUD, ready = false).mode())
        assertEquals(AiMode.NONE, config(AiMode.NONE, ready = true).mode())
    }
}
