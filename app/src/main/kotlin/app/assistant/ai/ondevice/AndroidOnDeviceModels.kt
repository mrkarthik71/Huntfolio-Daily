package app.assistant.ai.ondevice

import android.app.ActivityManager
import android.app.DownloadManager
import android.content.Context
import android.net.Uri
import android.os.Build
import app.assistant.domain.port.OnDeviceBlocker
import app.assistant.domain.port.OnDeviceModelInfo
import app.assistant.domain.port.OnDeviceModelState
import app.assistant.domain.port.OnDeviceModels
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Downloads, checks and deletes the on-device model. The file comes from Hugging Face through
 * Android's DownloadManager (resumable, Wi-Fi only unless the User allows mobile data) into this
 * app's own files folder; only the model file is fetched, nothing about the User is sent. A
 * finished file is accepted only if it starts with the GGUF signature and has a plausible size.
 */
@Singleton
class AndroidOnDeviceModels @Inject constructor(@param:ApplicationContext private val context: Context) : OnDeviceModels {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val downloads get() = context.getSystemService(DownloadManager::class.java)

    override val catalog: List<OnDeviceModelInfo> = CATALOG.map { it.info }

    override fun state(): Flow<OnDeviceModelState> = flow {
        while (true) {
            emit(current())
            delay(POLL_MS)
        }
    }.distinctUntilChanged()

    override fun isReady(): Boolean = current() is OnDeviceModelState.Ready

    /** The installed model's file, when one is ready. */
    fun readyFile(): File? = prefs.getString(KEY_READY, null)?.let(::fileFor)?.takeIf { it.isFile }

    fun blocker(): OnDeviceBlocker? = when {
        Build.SUPPORTED_ABIS.none { it == "arm64-v8a" } -> OnDeviceBlocker.NOT_ARM64
        !cpuHasDotProduct() -> OnDeviceBlocker.CPU_TOO_OLD
        totalRamMb() < MIN_RAM_MB -> OnDeviceBlocker.NOT_ENOUGH_MEMORY
        !LlamaNative.available -> OnDeviceBlocker.ENGINE_MISSING
        else -> null
    }

    @Suppress("ReturnCount") // one early return per state
    private fun current(): OnDeviceModelState {
        blocker()?.let { return OnDeviceModelState.Unsupported(it) }
        val pendingId = prefs.getLong(KEY_DOWNLOAD, -1L)
        val pendingModel = prefs.getString(KEY_PENDING, null)
        if (pendingId >= 0 && pendingModel != null) {
            when (val s = query(pendingId)) {
                is Dl.Running -> return OnDeviceModelState.Downloading(pendingModel, s.percent)
                Dl.Done -> finish(pendingModel)
                Dl.Failed -> {
                    clearPending()
                    return OnDeviceModelState.Failed(pendingModel)
                }
            }
        }
        val ready = prefs.getString(KEY_READY, null)
        return if (ready != null && fileFor(ready).isFile) OnDeviceModelState.Ready(ready) else OnDeviceModelState.NotDownloaded
    }

    override fun ensureDefaultModel() {
        if (prefs.getBoolean(KEY_USER_REMOVED, false) || blocker() != null) return
        when (current()) {
            is OnDeviceModelState.Ready, is OnDeviceModelState.Downloading, is OnDeviceModelState.Unsupported -> return
            else -> CATALOG.firstOrNull { it.info.recommended }?.let { start(it, wifiOnly = true) }
        }
    }

    override fun download(modelId: String, wifiOnly: Boolean) {
        val model = CATALOG.firstOrNull { it.info.id == modelId } ?: return
        prefs.edit().remove(KEY_USER_REMOVED).apply()
        start(model, wifiOnly)
    }

    private fun start(model: Model, wifiOnly: Boolean) {
        val modelId = model.info.id
        if (blocker() != null) return
        stopPending()
        val target = fileFor(modelId)
        target.parentFile?.mkdirs()
        target.delete()
        val request = DownloadManager.Request(Uri.parse(model.url))
            .setTitle(model.info.name)
            .setDestinationUri(Uri.fromFile(target))
            .setAllowedOverMetered(!wifiOnly)
            .setAllowedOverRoaming(false)
            .setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE)
        val id = runCatching { downloads.enqueue(request) }.getOrNull() ?: return
        prefs.edit().putLong(KEY_DOWNLOAD, id).putString(KEY_PENDING, modelId).apply()
    }

    /** The User cancelled: stop, and do not start again by itself. */
    override fun cancelDownload() {
        stopPending()
        prefs.edit().putBoolean(KEY_USER_REMOVED, true).apply()
    }

    private fun stopPending() {
        val id = prefs.getLong(KEY_DOWNLOAD, -1L)
        if (id >= 0) runCatching { downloads.remove(id) }
        prefs.getString(KEY_PENDING, null)?.let { pending -> if (pending != prefs.getString(KEY_READY, null)) fileFor(pending).delete() }
        clearPending()
    }

    override fun delete() {
        stopPending()
        modelsDir().listFiles()?.forEach { it.delete() }
        // A deliberate removal: Apex will not download a model again by itself.
        prefs.edit().remove(KEY_READY).putBoolean(KEY_USER_REMOVED, true).apply()
    }

    private fun finish(modelId: String) {
        clearPending()
        val f = fileFor(modelId)
        if (looksLikeGguf(f)) {
            // Only one model is kept: the new one replaces any other.
            modelsDir().listFiles()?.filter { it != f }?.forEach { it.delete() }
            prefs.edit().putString(KEY_READY, modelId).apply()
        } else {
            f.delete()
        }
    }

    private fun clearPending() {
        prefs.edit().remove(KEY_DOWNLOAD).remove(KEY_PENDING).apply()
    }

    private sealed interface Dl {
        data class Running(val percent: Int) : Dl

        data object Done : Dl

        data object Failed : Dl
    }

    private fun query(id: Long): Dl = runCatching {
        downloads.query(DownloadManager.Query().setFilterById(id))?.use { c ->
            if (!c.moveToFirst()) return@use Dl.Failed
            when (c.getInt(c.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))) {
                DownloadManager.STATUS_SUCCESSFUL -> Dl.Done
                DownloadManager.STATUS_FAILED -> Dl.Failed
                else -> {
                    val done = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                    val total = c.getLong(c.getColumnIndexOrThrow(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    Dl.Running(if (total > 0) (done * PERCENT / total).toInt() else 0)
                }
            }
        } ?: Dl.Failed
    }.getOrDefault(Dl.Failed)

    private fun modelsDir(): File = File(context.getExternalFilesDir(null) ?: context.filesDir, DIR)

    private fun fileFor(modelId: String): File = File(modelsDir(), "$modelId.gguf")

    private fun looksLikeGguf(f: File): Boolean = runCatching {
        f.length() > MIN_MODEL_BYTES && f.inputStream().use { s -> ByteArray(GGUF_MAGIC.size).also { s.read(it) }.contentEquals(GGUF_MAGIC) }
    }.getOrDefault(false)

    private fun totalRamMb(): Long {
        val info = ActivityManager.MemoryInfo()
        context.getSystemService(ActivityManager::class.java)?.getMemoryInfo(info)
        return info.totalMem / (BYTES_PER_KB * BYTES_PER_KB)
    }

    /** ARMv8.2 dot-product ("asimddp"), which the engine is built for. */
    private fun cpuHasDotProduct(): Boolean = runCatching { File("/proc/cpuinfo").readText().contains("asimddp") }.getOrDefault(false)

    private data class Model(val info: OnDeviceModelInfo, val url: String)

    companion object {
        const val QWEN_15B = "qwen2.5-1.5b-instruct-q4km"
        const val LLAMA_3B = "llama3.2-3b-instruct-q4km"
        private val CATALOG = listOf(
            Model(
                OnDeviceModelInfo(QWEN_15B, "Qwen 2.5 1.5B", sizeMb = 1_120, minRamMb = 5_500, recommended = true),
                "https://huggingface.co/Qwen/Qwen2.5-1.5B-Instruct-GGUF/resolve/main/qwen2.5-1.5b-instruct-q4_k_m.gguf",
            ),
            Model(
                OnDeviceModelInfo(LLAMA_3B, "Llama 3.2 3B", sizeMb = 2_020, minRamMb = 7_000, recommended = false),
                "https://huggingface.co/bartowski/Llama-3.2-3B-Instruct-GGUF/resolve/main/Llama-3.2-3B-Instruct-Q4_K_M.gguf",
            ),
        )
        private const val PREFS = "ondevice_model"
        private const val KEY_DOWNLOAD = "download_id"
        private const val KEY_PENDING = "pending_model"
        private const val KEY_READY = "ready_model"
        private const val KEY_USER_REMOVED = "user_removed"
        private const val DIR = "models"
        private const val POLL_MS = 1_000L
        private const val PERCENT = 100L
        private const val BYTES_PER_KB = 1024L
        private const val MIN_RAM_MB = 5_500L
        private const val MIN_MODEL_BYTES = 100L * 1024 * 1024
        private val GGUF_MAGIC = byteArrayOf('G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte())
    }
}
