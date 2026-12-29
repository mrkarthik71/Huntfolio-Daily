package app.assistant.domain.engine.create

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class ContentRulesTest {
    private val now = Instant.parse("2026-12-29T10:00:00Z")
    private val today = LocalDate.of(2026, 12, 29) // a Tuesday

    private fun piece(
        id: Long = 1,
        stage: ContentStage = ContentStage.SCRIPT,
        framework: Framework? = Framework.QUESTION_LADDER,
        format: ContentFormat = ContentFormat.REEL,
        publishOn: LocalDate? = null,
        postedOn: LocalDate? = null,
    ) = ContentPiece(
        id, "Title", format, stage, Platform.INSTAGRAM, framework,
        framework?.let(
            ScriptRules::template,
        ).orEmpty(),
        "", publishOn, postedOn, createdAt = now, updatedAt = now,
    )

    @Test
    fun ideaTakesTheFirstLineAsTitleAndHasNoScriptYet() {
        val p = ScriptRules.idea("Budget 2027 in 60 seconds\nuse the pie chart", now)!!
        assertEquals("Budget 2027 in 60 seconds", p.title)
        assertEquals("use the pie chart", p.notes)
        assertNull(p.framework)
        assertTrue(p.sections.isEmpty())
        assertNull(ScriptRules.idea("   ", now))
    }

    @Test
    fun formatIsGuessedFromTheIdea() {
        assertEquals(ContentFormat.CAROUSEL, ScriptRules.guessFormat("5 slides on revision"))
        assertEquals(ContentFormat.YOUTUBE, ScriptRules.guessFormat("YouTube deep dive on polity"))
        assertEquals(ContentFormat.EXAM, ScriptRules.guessFormat("UPSC answer writing"))
        assertEquals(ContentFormat.REEL, ScriptRules.guessFormat("morning routine"))
    }

    @Test
    fun everyFrameworkOpensWithAHookAndLaysOutItsParts() {
        Framework.entries.forEach { f ->
            assertTrue(f.name, f.parts.any { it.opens })
            assertEquals(f.parts, ScriptRules.template(f).map { it.kind })
            f.more?.let { assertTrue(f.name, it in f.parts) }
        }
    }

    @Test
    fun pickingAFrameworkTurnsAnIdeaIntoAScript() {
        val idea = ScriptRules.idea("Why toppers revise backwards", now)!!
        val p = ScriptRules.reframe(idea, Framework.MYTH_FACT)
        assertEquals(Framework.MYTH_FACT, p.framework)
        assertEquals(ContentStage.SCRIPT, p.stage)
        assertEquals(Framework.MYTH_FACT.parts, p.sections.map { it.kind })
    }

    @Test
    fun reframingKeepsEverythingWritten() {
        val ladder = piece().let { p ->
            p.copy(
                sections = p.sections.map {
                    when (it.kind) {
                        SectionKind.HOOK -> it.copy(text = "You revise wrong")
                        SectionKind.SOLUTION -> it.copy(text = "Start from the last chapter")
                        SectionKind.QUESTION -> it.copy(text = "Why does order matter?")
                        else -> it
                    }
                },
            )
        }
        val p = ScriptRules.reframe(ladder, Framework.PROBLEM_SOLUTION)
        assertEquals("You revise wrong", p.hook)
        assertEquals("Start from the last chapter", p.sections.first { it.kind == SectionKind.SOLUTION }.text)
        // The question has no place in problem → solution, so it waits in the notes.
        assertTrue(p.notes.contains("Why does order matter?"))
        // The opener carries across kinds too: a hook becomes the carousel's cover.
        assertEquals("You revise wrong", ScriptRules.reframe(ladder, Framework.CAROUSEL).hook)
    }

    @Test
    fun spokenTimeLeavesOutTopicAndCaption() {
        val words = List(150) { "word" }.joinToString(" ")
        val sections = listOf(ScriptSection(SectionKind.TOPIC, words), ScriptSection(SectionKind.HOOK, words), ScriptSection(SectionKind.CAPTION, words))
        assertEquals(60, ScriptRules.seconds(sections))
        assertEquals(0, ScriptRules.seconds(emptyList()))
        assertEquals(1, ScriptRules.seconds(listOf(ScriptSection(SectionKind.HOOK, "hi"))))
    }

    @Test
    fun checksPutTheHookFirst() {
        assertEquals(ScriptCheck.NO_HOOK, ScriptRules.checks(piece()).first())
        val long = piece().let { p ->
            p.copy(
                sections = p.sections.map {
                    if (it.kind ==
                        SectionKind.HOOK
                    ) {
                        it.copy(text = List(20) { "w" }.joinToString(" "))
                    } else {
                        it
                    }
                },
            )
        }
        assertEquals(ScriptCheck.LONG_HOOK, ScriptRules.checks(long).first())
        val ready = piece(stage = ContentStage.READY).let { p -> p.copy(sections = p.sections.map { it.copy(text = "a short line here") }) }
        assertTrue(ScriptCheck.NO_DATE in ScriptRules.checks(ready))
        assertFalse(ScriptCheck.NO_DATE in ScriptRules.checks(ready.copy(publishOn = today)))
        assertTrue(ScriptRules.checks(piece(framework = null)).isEmpty())
        val half = piece().let { p -> p.copy(sections = p.sections.mapIndexed { i, s -> if (i < 3) s.copy(text = "a line") else s }) }
        assertFalse(ScriptCheck.NO_CTA in ScriptRules.checks(half))
        val noEnd = piece().let { p -> p.copy(sections = p.sections.map { if (it.kind == SectionKind.CTA) it else it.copy(text = "a line") }) }
        assertTrue(ScriptCheck.NO_CTA in ScriptRules.checks(noEnd))
    }

    @Test
    fun writtenFormatsSkipFilming() {
        assertEquals(ContentStage.READY, ScriptRules.next(ContentFormat.POST, ContentStage.SCRIPT))
        assertEquals(ContentStage.POSTED, ScriptRules.next(ContentFormat.POST, ContentStage.READY))
        assertEquals(ContentStage.FILMED, ScriptRules.next(ContentFormat.REEL, ContentStage.READY))
        assertNull(ScriptRules.next(ContentFormat.REEL, ContentStage.POSTED))
        assertEquals(ContentStage.READY, ScriptRules.setFormat(piece(stage = ContentStage.EDITED), ContentFormat.POST).stage)
    }

    @Test
    fun repeatablePartsCanBeAddedAndRemovedButNeverAllRemoved() {
        val p = piece(framework = Framework.HOW_TO)
        val more = ScriptRules.addPart(p)
        assertEquals(4, more.sections.count { it.kind == SectionKind.STEP })
        assertEquals(SectionKind.CTA, more.sections.last().kind)
        val hookIndex = p.sections.indexOfFirst { it.kind == SectionKind.HOOK }
        assertEquals(p, ScriptRules.removePart(p, hookIndex))
        assertEquals(piece(framework = Framework.STORY), ScriptRules.addPart(piece(framework = Framework.STORY)))
    }

    @Test
    fun weekCountsPostedScheduledAndTheGap() {
        val monday = LocalDate.of(2026, 12, 28)
        val pieces = listOf(
            piece(1, ContentStage.POSTED, postedOn = monday),
            piece(2, ContentStage.READY, publishOn = today.plusDays(2)),
            piece(3, ContentStage.READY, publishOn = today.plusDays(9)),
        )
        val w = ContentPlan.week(pieces, today, 4)
        assertEquals(1, w.posted)
        assertEquals(1, w.scheduled)
        assertEquals(2, ContentPlan.gap(w))
    }

    @Test
    fun streakCountsWholeWeeksThatMetTheGoal() {
        val monday = LocalDate.of(2026, 12, 28)
        val pieces = (1..3).map { w -> piece(w.toLong(), ContentStage.POSTED, postedOn = monday.minusWeeks(w.toLong())) }
        assertEquals(3, ContentPlan.streak(pieces, today, 1))
        assertEquals(4, ContentPlan.streak(pieces + piece(9, ContentStage.POSTED, postedOn = today), today, 1))
        assertEquals(0, ContentPlan.streak(pieces, today, 2))
    }

    @Test
    fun upNextPutsDatedWorkFirstAndLeavesOutIdeasAndPosted() {
        val pieces = listOf(
            piece(1, ContentStage.IDEA),
            piece(2, ContentStage.SCRIPT),
            piece(3, ContentStage.READY, publishOn = today.plusDays(3)),
            piece(4, ContentStage.EDITED, publishOn = today),
            piece(5, ContentStage.POSTED, postedOn = today),
            piece(6, ContentStage.FILMED),
        )
        assertEquals(listOf(4L, 3L, 6L), ContentPlan.upNext(pieces).map { it.id })
        assertEquals(listOf(1L), ContentPlan.ideas(pieces).map { it.id })
    }
}
