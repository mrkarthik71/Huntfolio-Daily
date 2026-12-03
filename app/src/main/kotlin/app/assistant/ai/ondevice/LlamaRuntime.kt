package app.assistant.ai.ondevice

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Runs the downloaded model with llama.cpp. The model is loaded on first use and unloaded after a
 * short idle time so it does not hold about a gigabyte of memory in the background. Every answer
 * is constrained to one JSON object, which the Output_Validator then checks as usual.
 */
@Singleton
class LlamaRuntime @Inject constructor(private val models: AndroidOnDeviceModels) : OnDeviceRuntime {
    private val lock = Mutex()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var handle = 0L
    private var loadedPath: String? = null
    private var idle: Job? = null

    override suspend fun generate(prompt: String, body: String): String = lock.withLock {
        idle?.cancel()
        val file = checkNotNull(models.readyFile()) { "no model" }
        if (handle == 0L || loadedPath != file.absolutePath) {
            unloadNow()
            handle = LlamaNative.load(file.absolutePath.toByteArray(), CONTEXT_TOKENS, threads())
            check(handle != 0L) { "model did not load" }
            loadedPath = file.absolutePath
        }
        val h = handle
        val work = scope.async(Dispatchers.IO) { LlamaNative.generate(h, prompt.toByteArray(), body.toByteArray(), MAX_ANSWER_TOKENS, true) }
        try {
            String(work.await(), Charsets.UTF_8)
        } catch (e: CancellationException) {
            // The gateway timed out or the screen went away: stop the native loop at the next token.
            LlamaNative.cancel()
            throw e
        } finally {
            idle = scope.launch {
                delay(IDLE_UNLOAD_MS)
                lock.withLock { unloadNow() }
            }
        }
    }

    private fun unloadNow() {
        if (handle != 0L) LlamaNative.unload(handle)
        handle = 0L
        loadedPath = null
    }

    /** Big cores only: half the cores, between 2 and 6. */
    private fun threads(): Int = (Runtime.getRuntime().availableProcessors() / 2).coerceIn(MIN_THREADS, MAX_THREADS)

    private companion object {
        const val CONTEXT_TOKENS = 4096
        const val MAX_ANSWER_TOKENS = 384
        const val IDLE_UNLOAD_MS = 90_000L
        const val MIN_THREADS = 2
        const val MAX_THREADS = 6
    }
}

/** Availability for the provider: the phone can run a model and one is downloaded. */
class LlamaAvailability @Inject constructor(private val models: AndroidOnDeviceModels) : OnDeviceAvailability {
    override fun unavailableReason(): OnDeviceUnavailable? = when {
        models.blocker() == app.assistant.domain.port.OnDeviceBlocker.NOT_ENOUGH_MEMORY -> OnDeviceUnavailable.NOT_ENOUGH_MEMORY
        models.blocker() != null -> OnDeviceUnavailable.OS_TOO_OLD
        models.readyFile() == null -> OnDeviceUnavailable.MODEL_NOT_PRESENT
        else -> null
    }
}
