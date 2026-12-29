package app.assistant.domain.engine.companion

import app.assistant.domain.engine.tasks.Iou
import app.assistant.domain.engine.upkeep.Renewal
import app.assistant.domain.engine.upkeep.RenewalKind
import app.assistant.domain.model.DateKind
import app.assistant.domain.model.FollowUp
import app.assistant.domain.model.ImportantDate
import app.assistant.domain.model.KeepInTouch
import app.assistant.domain.model.Paise
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CompanionRulesTest {
    private val today = LocalDate.of(2026, 12, 14)

    private fun kinds(f: CompanionFacts) = CompanionRules.signals(f).map { it.kind }

    @Test
    fun renewalPostsInsideItsLeadOnly() {
        val soon = Renewal(1, RenewalKind.values().first(), "Bike insurance", today.plusDays(3), Paise(150_000), null, 7, "")
        val far = soon.copy(id = 2, dueOn = today.plusDays(40))
        val s = CompanionRules.signals(CompanionFacts(today, renewals = listOf(soon, far)))
        assertEquals(1, s.size)
        assertEquals("renew:1:${today.plusDays(3)}", s.single().refKey)
        assertEquals(3, s.single().days)
    }

    @Test
    fun billsFromThreeDaysLateToTwoDaysAhead() {
        val bills = listOf(-4, -3, 0, 2, 3).mapIndexed { i, d -> BillDue(i.toLong(), "Power", Paise(90_000), today.plusDays(d.toLong())) }
        assertEquals(3, kinds(CompanionFacts(today, bills = bills)).count { it == SignalKind.BILL })
    }

    @Test
    fun studyBehindOnlyUnderHalf() {
        val s = CompanionRules.signals(CompanionFacts(today, study = listOf(StudyDay(1, "NEET", 240, 100), StudyDay(2, "Maths", 120, 60))))
        assertEquals(1, s.size)
        assertEquals(140, s.single().days)
        assertEquals("100", s.single().extra)
    }

    @Test
    fun draftsNeedTheSwitch() {
        val bday = ImportantDate(5, "Asha", DateKind.BIRTHDAY, LocalDate.of(1995, 12, 14), yearly = true)
        val owed = Iou(1, "Ravi", Paise(50_000), theyOwe = true, note = "dinner", createdOn = today.minusDays(20), settledOn = null)
        val friend = KeepInTouch(3, "Meena", 30, today.minusDays(60))
        val facts = CompanionFacts(today, dates = listOf(bday to today), ious = listOf(owed), catchUp = listOf(friend))
        assertTrue(CompanionRules.signals(facts).isEmpty())
        val on = kinds(facts.copy(drafts = true))
        assertEquals(listOf(SignalKind.BIRTHDAY_WISH, SignalKind.PAY_REMINDER, SignalKind.CATCH_UP), on)
    }

    @Test
    fun payReminderWaitsTwoWeeksAndRepeatsByFortnight() {
        val lent = today.minusDays(14)
        fun keys(on: LocalDate) = CompanionRules.signals(
            CompanionFacts(on, drafts = true, ious = listOf(Iou(1, "Ravi", Paise(50_000), true, "", lent, null))),
        ).map { it.refKey }
        assertTrue(keys(today.minusDays(4)).isEmpty())
        assertEquals(keys(today), keys(today.plusDays(6)))
        assertFalse(keys(today) == keys(today.plusDays(14)))
    }

    @Test
    fun followUpsDueAndReadPile() {
        val due = FollowUp(7, "Kiran", "the quote", today, done = false, createdOn = today.minusDays(3))
        val later = due.copy(id = 8, nudgeOn = today.plusDays(2))
        val k = kinds(CompanionFacts(today, followUps = listOf(due, later), unreadStale = 4))
        assertEquals(listOf(SignalKind.FOLLOW_UP, SignalKind.READ_PILE), k)
        assertTrue(kinds(CompanionFacts(today, unreadStale = 2)).isEmpty())
    }

    @Test
    fun onlyDecisionsAndDraftsNotify() {
        assertTrue(CompanionRules.worthNotifying(SignalKind.BILL))
        assertTrue(CompanionRules.worthNotifying(SignalKind.BIRTHDAY_WISH))
        assertFalse(CompanionRules.worthNotifying(SignalKind.RENEWAL))
        assertFalse(CompanionRules.worthNotifying(SignalKind.READ_PILE))
    }

    @Test
    fun snoozedAndClosedPostsHide() {
        val p = ThreadPost(1, "x", PostKind.HEADS_UP, java.time.Instant.EPOCH, "t", "b", null, null, PostState.OPEN)
        assertTrue(p.visibleOn(today))
        assertFalse(p.copy(snoozedUntil = today.plusDays(1)).visibleOn(today))
        assertTrue(p.copy(snoozedUntil = today).visibleOn(today))
        assertFalse(p.copy(state = PostState.DONE).visibleOn(today))
    }

    @Test
    fun contentDueTodayAndAWeekGapLateInTheWeek() {
        val due = ContentDue(4, "Budget reel", today)
        val far = ContentDue(5, "Later", today.plusDays(3))
        val monday = today // 2026-12-14 is a Monday
        assertEquals(listOf(SignalKind.CONTENT_DUE), kinds(CompanionFacts(monday, content = listOf(due, far), contentGap = 2)))
        val thursday = today.plusDays(3)
        assertEquals(listOf(SignalKind.CONTENT_GAP), kinds(CompanionFacts(thursday, contentGap = 2)))
    }
}
