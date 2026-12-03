package app.assistant.domain.engine.reading

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class ReadLaterRulesTest {
    @Test
    fun findsTheLinkAndATitle() {
        val f = ReadLaterRules.find("How compound interest works - https://example.com/articles/compound?id=4.")!!
        assertEquals("https://example.com/articles/compound?id=4", f.url)
        assertEquals("How compound interest works", f.title)
        assertEquals("example.com", ReadLaterRules.find("https://www.example.com/a")!!.title)
        assertNull(ReadLaterRules.find("no link here"))
    }

    @Test
    fun onlyWebLinksOpen() {
        assertTrue(ReadLaterRules.isWebLink("https://example.com"))
        assertFalse(ReadLaterRules.isWebLink("intent://scan#Intent;end"))
        assertFalse(ReadLaterRules.isWebLink("file:///sdcard/x"))
    }

    @Test
    fun staleCountsOldUnreadOnly() {
        val today = LocalDate.of(2026, 12, 3)
        val items = listOf(
            ReadItem(1, "https://a.example", "a", today.minusDays(10), null, ""),
            ReadItem(2, "https://b.example", "b", today.minusDays(10), today, ""),
            ReadItem(3, "https://c.example", "c", today.minusDays(2), null, ""),
        )
        assertEquals(1, ReadLaterRules.staleCount(items, today))
    }
}
