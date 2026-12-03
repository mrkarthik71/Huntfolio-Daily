package app.assistant.ui.extras

import android.content.Context
import android.speech.tts.TextToSpeech
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import java.util.Locale

/**
 * Reads text aloud with the phone's own text-to-speech engine, in the app's language (English,
 * Hindi or Tamil) when the engine has that voice. Nothing is sent anywhere by the app; most engines
 * work offline once their voice data is on the phone.
 */
class Speaker internal constructor(context: Context) {
    var speaking by mutableStateOf(false)
        private set
    private var ready = false
    private var pending: String? = null
    private val locale: Locale = context.resources.configuration.locales[0]
    private val tts: TextToSpeech = TextToSpeech(context.applicationContext) { status ->
        ready = status == TextToSpeech.SUCCESS
        if (ready) {
            setLanguage()
            pending?.let { say(it) }
        }
        pending = null
    }

    private fun setLanguage() {
        val r = tts.setLanguage(locale)
        if (r == TextToSpeech.LANG_MISSING_DATA || r == TextToSpeech.LANG_NOT_SUPPORTED) tts.setLanguage(Locale.ENGLISH)
        tts.setOnUtteranceProgressListener(object : android.speech.tts.UtteranceProgressListener() {
            override fun onStart(utteranceId: String?) {
                speaking = true
            }

            override fun onDone(utteranceId: String?) {
                speaking = false
            }

            @Deprecated("Deprecated in Java")
            override fun onError(utteranceId: String?) {
                speaking = false
            }
        })
    }

    /** Speaks [text], or stops if it is already speaking. */
    fun toggle(text: String) {
        if (speaking) stop() else say(text)
    }

    private fun say(text: String) {
        if (!ready) {
            pending = text
            return
        }
        speaking = true
        tts.speak(text, TextToSpeech.QUEUE_FLUSH, null, UTTERANCE)
    }

    fun stop() {
        tts.stop()
        speaking = false
    }

    internal fun shutdown() {
        tts.stop()
        tts.shutdown()
    }

    private companion object {
        const val UTTERANCE = "apex-brief"
    }
}

@Composable
fun rememberSpeaker(): Speaker {
    val context = LocalContext.current
    val speaker = remember { Speaker(context) }
    DisposableEffect(speaker) { onDispose { speaker.shutdown() } }
    return speaker
}
