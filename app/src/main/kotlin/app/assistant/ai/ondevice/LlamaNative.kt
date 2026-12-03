package app.assistant.ai.ondevice

/** The JNI bridge to llama.cpp (src/main/cpp/apex_llm.cpp). Text crosses as UTF-8 bytes. */
internal object LlamaNative {
    /** False on phones without the library (non-arm64), so callers treat the engine as missing. */
    val available: Boolean by lazy { runCatching { System.loadLibrary("apex_llm") }.isSuccess }

    /** Returns a handle, or 0 when the model could not be loaded. */
    external fun load(path: ByteArray, nCtx: Int, nThreads: Int): Long

    external fun generate(handle: Long, system: ByteArray, user: ByteArray, maxTokens: Int, json: Boolean): ByteArray

    external fun cancel()

    external fun unload(handle: Long)
}
