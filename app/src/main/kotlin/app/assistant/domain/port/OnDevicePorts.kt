package app.assistant.domain.port

import kotlinx.coroutines.flow.Flow

/** A model Apex can download and run on the phone. */
data class OnDeviceModelInfo(val id: String, val name: String, val sizeMb: Int, val minRamMb: Int, val recommended: Boolean)

/** Why the phone cannot run an on-device model at all. */
enum class OnDeviceBlocker { NOT_ARM64, CPU_TOO_OLD, NOT_ENOUGH_MEMORY, ENGINE_MISSING }

sealed interface OnDeviceModelState {
    data class Unsupported(val blocker: OnDeviceBlocker) : OnDeviceModelState

    data object NotDownloaded : OnDeviceModelState

    data class Downloading(val modelId: String, val percent: Int) : OnDeviceModelState

    data class Ready(val modelId: String) : OnDeviceModelState

    data class Failed(val modelId: String) : OnDeviceModelState
}

/**
 * The on-device AI models: which can run here, download (the model file only; no user data is
 * sent), and delete. Nothing is downloaded until the User taps Download.
 */
interface OnDeviceModels {
    val catalog: List<OnDeviceModelInfo>

    fun state(): Flow<OnDeviceModelState>

    /** True when a model is on the phone and the phone can run it. */
    fun isReady(): Boolean

    fun download(modelId: String, wifiOnly: Boolean)

    fun cancelDownload()

    fun delete()

    /**
     * Starts the recommended model on Wi-Fi when the phone can run one and none is on the phone or on
     * its way. Does nothing after the User deleted a model, so a deliberate removal is respected.
     */
    fun ensureDefaultModel() = Unit
}
