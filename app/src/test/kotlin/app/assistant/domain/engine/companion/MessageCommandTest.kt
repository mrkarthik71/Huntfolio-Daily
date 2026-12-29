package app.assistant.domain.engine.companion

import app.assistant.domain.engine.ask.AskAction
import app.assistant.domain.engine.ask.AskActions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class MessageCommandTest {
    @Test
    fun readsTheCommonForms() {
        assertEquals(MessageCommand.Parsed("Ravi", "I'll be late", Channel.ANY), MessageCommand.parse("message Ravi I'll be late"))
        assertEquals(MessageCommand.Parsed("Amma", "Reached home", Channel.SMS), MessageCommand.parse("text Amma reached home"))
        assertEquals(Channel.WHATSAPP, MessageCommand.parse("whatsapp Priya see you at 7")!!.channel)
        assertEquals(MessageCommand.Parsed("Ravi", "The meeting moved", Channel.ANY), MessageCommand.parse("tell Ravi that the meeting moved"))
        assertEquals(MessageCommand.Parsed("boss", "Running late", Channel.EMAIL), MessageCommand.parse("email boss: running late"))
        assertEquals(MessageCommand.Parsed("Ravi", "Main late hoon", Channel.ANY), MessageCommand.parse("Ravi ko bolo main late hoon"))
    }

    @Test
    fun ignoresWhatIsNotAMessage() {
        assertNull(MessageCommand.parse("tell me about my bills"))
        assertNull(MessageCommand.parse("message"))
        assertNull(MessageCommand.parse("how much did I spend"))
    }

    @Test
    fun askTurnsItIntoADraftCommand() {
        val a = AskActions.parse("whatsapp Priya see you at 7", LocalDate.of(2026, 12, 14))
        assertTrue(a is AskAction.SendMessage)
        assertEquals("Priya", (a as AskAction.SendMessage).to)
    }

    @Test
    fun ideaCommandsSaveIdeasNotMessages() {
        val d = LocalDate.of(2026, 12, 29)
        assertEquals(AskAction.AddIdea("budget in 60 seconds"), AskActions.parse("idea: budget in 60 seconds", d))
        assertEquals(AskAction.AddIdea("morning routine for exam days"), AskActions.parse("reel idea morning routine for exam days", d))
    }
}
