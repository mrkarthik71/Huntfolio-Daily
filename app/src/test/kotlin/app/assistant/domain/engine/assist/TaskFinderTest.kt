package app.assistant.domain.engine.assist

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class TaskFinderTest {
    private val fri = LocalDate.of(2026, 12, 4)

    @Test
    fun meetingNotesBecomeTasks() {
        val notes = """
            Project sync notes
            - Send the revised quote to the client by Monday
            - Ravi to check the server logs
            * Book the conference room tomorrow
            We discussed the budget for next quarter.
        """.trimIndent()
        val found = TaskFinder.find(notes, fri)
        assertEquals(
            listOf("Send the revised quote to the client", "Ravi to check the server logs", "Book the conference room"),
            found.map { it.title },
        )
        assertEquals(LocalDate.of(2026, 12, 7), found[0].on)
        assertEquals(fri.plusDays(1), found[2].on)
    }

    @Test
    fun messagesWithRequestsAndReminders() {
        val msg = "Hi! Please pay the electricity bill today. Also don't forget to renew the car insurance this week. How are you?"
        val found = TaskFinder.find(msg, fri)
        assertEquals(listOf("Pay the electricity bill", "Renew the car insurance"), found.map { it.title })
        assertEquals(FoundWhen.TODAY, found[0].whenHint)
        assertEquals(FoundWhen.THIS_WEEK, found[1].whenHint)
    }

    @Test
    fun chatterAndQuestionsAreNotTasks() {
        assertTrue(TaskFinder.find("Hope you had a nice weekend. Did you see the match?", fri).isEmpty())
        assertTrue(TaskFinder.find("Can you call me?", fri).isEmpty())
    }

    @Test
    fun duplicatesAreMerged() {
        assertEquals(1, TaskFinder.find("- Call the bank\n- call the bank", fri).size)
    }
}
