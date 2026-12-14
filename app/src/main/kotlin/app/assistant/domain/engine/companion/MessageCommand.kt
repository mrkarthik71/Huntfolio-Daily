package app.assistant.domain.engine.companion

/**
 * Reads "message Ravi I'll be late", "text Amma reached home", "whatsapp Priya see you at 7",
 * "tell Ravi that the meeting moved", "email boss: running late", "Ravi ko bolo main late hoon".
 * The result is only a draft; nothing is sent until the User sends it from their own app.
 */
object MessageCommand {
    data class Parsed(val to: String, val text: String, val channel: Channel)

    private val opt = setOf(RegexOption.IGNORE_CASE)
    private val english = Regex("^(message|msg|text|sms|whatsapp|wa|email|mail|tell)\\s+([\\p{L}][\\p{L} .'-]{0,40}?)\\s*(?:that|:|,|-)?\\s+(.{2,})$", opt)
    private val hinglish = Regex("^([\\p{L}][\\p{L} .'-]{0,40}?)\\s+ko\\s+(?:bolo|batao|message karo|msg karo)\\s*(?:ki|:)?\\s+(.{2,})$", opt)

    fun parse(text: String): Parsed? {
        val t = text.trim()
        english.find(t)?.let { m ->
            val channel = when (m.groupValues[1].lowercase()) {
                "whatsapp", "wa" -> Channel.WHATSAPP
                "text", "sms" -> Channel.SMS
                "email", "mail" -> Channel.EMAIL
                else -> Channel.ANY
            }
            return clean(m.groupValues[2], m.groupValues[3], channel)
        }
        hinglish.find(t)?.let { m -> return clean(m.groupValues[1], m.groupValues[2], Channel.ANY) }
        return null
    }

    private fun clean(to: String, body: String, channel: Channel): Parsed? {
        val name = to.trim().trimEnd('.', ',', ':')
        val msg = body.trim()
        if (name.isEmpty() || msg.isEmpty() || name.lowercase() in NOT_NAMES) return null
        return Parsed(name.take(MAX_NAME), msg.replaceFirstChar { it.uppercase() }.take(MAX_TEXT), channel)
    }

    private val NOT_NAMES = setOf("me", "my", "the", "a", "about", "how")
    const val MAX_NAME = 40
    const val MAX_TEXT = 1_000
}
