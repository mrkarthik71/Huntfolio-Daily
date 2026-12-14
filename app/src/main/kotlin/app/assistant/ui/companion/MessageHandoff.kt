package app.assistant.ui.companion

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import app.assistant.domain.engine.companion.Channel

/**
 * Hands a prepared message to the User's own messaging app. Apex never sends anything: the other
 * app opens with the text filled in and the User taps Send there (or does not). No SMS permission.
 */
object MessageHandoff {
    private const val WHATSAPP = "com.whatsapp"

    /** Returns false when no app on the phone can take the message. */
    fun open(context: Context, channel: Channel, text: String, chooserTitle: String): Boolean {
        val intent = when (channel) {
            Channel.SMS -> Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")).putExtra("sms_body", text)
            Channel.EMAIL -> Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")).putExtra(Intent.EXTRA_TEXT, text)
            Channel.WHATSAPP -> plain(text).setPackage(WHATSAPP)
            Channel.ANY -> Intent.createChooser(plain(text), chooserTitle)
        }.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: ActivityNotFoundException) {
            false
        } catch (_: SecurityException) {
            false
        }
    }

    private fun plain(text: String) = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text)
}
