package app.assistant.ui.create

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import app.assistant.R
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.Framework
import app.assistant.domain.engine.create.Platform
import app.assistant.domain.engine.create.ScriptCheck
import app.assistant.domain.engine.create.SectionKind
import app.assistant.ui.designsystem.AssistantType

internal fun formatLabel(k: ContentFormat): Int = when (k) {
    ContentFormat.REEL -> R.string.create_fmt_reel
    ContentFormat.YOUTUBE -> R.string.create_fmt_youtube
    ContentFormat.POST -> R.string.create_fmt_post
    ContentFormat.CAROUSEL -> R.string.create_fmt_carousel
    ContentFormat.EXAM -> R.string.create_fmt_exam
}

internal fun stageLabel(k: ContentStage): Int = when (k) {
    ContentStage.IDEA -> R.string.create_stage_idea
    ContentStage.SCRIPT -> R.string.create_stage_script
    ContentStage.READY -> R.string.create_stage_ready
    ContentStage.FILMED -> R.string.create_stage_filmed
    ContentStage.EDITED -> R.string.create_stage_edited
    ContentStage.POSTED -> R.string.create_stage_posted
}

/** The key that moves a piece on: "Script it", "Mark filmed", "Mark posted". */
internal fun nextLabel(k: ContentStage): Int = when (k) {
    ContentStage.IDEA -> R.string.create_next_idea
    ContentStage.SCRIPT -> R.string.create_next_script
    ContentStage.READY -> R.string.create_next_ready
    ContentStage.FILMED -> R.string.create_next_filmed
    ContentStage.EDITED -> R.string.create_next_edited
    ContentStage.POSTED -> R.string.create_next_posted
}

internal fun platformLabel(k: Platform): Int = when (k) {
    Platform.INSTAGRAM -> R.string.create_pf_instagram
    Platform.YOUTUBE -> R.string.create_pf_youtube
    Platform.LINKEDIN -> R.string.create_pf_linkedin
    Platform.X -> R.string.create_pf_x
    Platform.OTHER -> R.string.create_pf_other
}

internal fun frameworkLabel(k: Framework): Int = when (k) {
    Framework.QUESTION_LADDER -> R.string.create_fw_question_ladder
    Framework.PROBLEM_SOLUTION -> R.string.create_fw_problem_solution
    Framework.MYTH_FACT -> R.string.create_fw_myth_fact
    Framework.MISTAKES -> R.string.create_fw_mistakes
    Framework.STORY -> R.string.create_fw_story
    Framework.HOW_TO -> R.string.create_fw_how_to
    Framework.HOT_TAKE -> R.string.create_fw_hot_take
    Framework.EXAM_EXPLAINER -> R.string.create_fw_exam_explainer
    Framework.YOUTUBE_LONG -> R.string.create_fw_youtube_long
    Framework.CAROUSEL -> R.string.create_fw_carousel
}

/** One line on when to use the framework. */
internal fun frameworkUse(k: Framework): Int = when (k) {
    Framework.QUESTION_LADDER -> R.string.create_fwuse_question_ladder
    Framework.PROBLEM_SOLUTION -> R.string.create_fwuse_problem_solution
    Framework.MYTH_FACT -> R.string.create_fwuse_myth_fact
    Framework.MISTAKES -> R.string.create_fwuse_mistakes
    Framework.STORY -> R.string.create_fwuse_story
    Framework.HOW_TO -> R.string.create_fwuse_how_to
    Framework.HOT_TAKE -> R.string.create_fwuse_hot_take
    Framework.EXAM_EXPLAINER -> R.string.create_fwuse_exam_explainer
    Framework.YOUTUBE_LONG -> R.string.create_fwuse_youtube_long
    Framework.CAROUSEL -> R.string.create_fwuse_carousel
}

internal fun sectionLabel(k: SectionKind): Int = when (k) {
    SectionKind.TOPIC -> R.string.create_sec_topic
    SectionKind.HOOK -> R.string.create_sec_hook
    SectionKind.CLAIM -> R.string.create_sec_claim
    SectionKind.COVER -> R.string.create_sec_cover
    SectionKind.QUESTION -> R.string.create_sec_question
    SectionKind.ANSWER -> R.string.create_sec_answer
    SectionKind.BIG_QUESTION -> R.string.create_sec_big_question
    SectionKind.SOLUTION -> R.string.create_sec_solution
    SectionKind.PROBLEM -> R.string.create_sec_problem
    SectionKind.CAUSE -> R.string.create_sec_cause
    SectionKind.PROOF -> R.string.create_sec_proof
    SectionKind.MYTH -> R.string.create_sec_myth
    SectionKind.BELIEF -> R.string.create_sec_belief
    SectionKind.FACT -> R.string.create_sec_fact
    SectionKind.INSTEAD -> R.string.create_sec_instead
    SectionKind.MISTAKE -> R.string.create_sec_mistake
    SectionKind.BEFORE -> R.string.create_sec_before
    SectionKind.TURN -> R.string.create_sec_turn
    SectionKind.AFTER -> R.string.create_sec_after
    SectionKind.LESSON -> R.string.create_sec_lesson
    SectionKind.PROMISE -> R.string.create_sec_promise
    SectionKind.STEP -> R.string.create_sec_step
    SectionKind.REASON -> R.string.create_sec_reason
    SectionKind.EXAMPLE -> R.string.create_sec_example
    SectionKind.COUNTER -> R.string.create_sec_counter
    SectionKind.STANCE -> R.string.create_sec_stance
    SectionKind.CONCEPT -> R.string.create_sec_concept
    SectionKind.QUIZ -> R.string.create_sec_quiz
    SectionKind.RECAP -> R.string.create_sec_recap
    SectionKind.CHAPTER -> R.string.create_sec_chapter
    SectionKind.SLIDE -> R.string.create_sec_slide
    SectionKind.SUMMARY -> R.string.create_sec_summary
    SectionKind.CAPTION -> R.string.create_sec_caption
    SectionKind.CTA -> R.string.create_sec_cta
}

/** The question each part answers, shown inside it while it is empty. */
internal fun sectionHint(k: SectionKind): Int = when (k) {
    SectionKind.TOPIC -> R.string.create_hint_topic
    SectionKind.HOOK -> R.string.create_hint_hook
    SectionKind.CLAIM -> R.string.create_hint_claim
    SectionKind.COVER -> R.string.create_hint_cover
    SectionKind.QUESTION -> R.string.create_hint_question
    SectionKind.ANSWER -> R.string.create_hint_answer
    SectionKind.BIG_QUESTION -> R.string.create_hint_big_question
    SectionKind.SOLUTION -> R.string.create_hint_solution
    SectionKind.PROBLEM -> R.string.create_hint_problem
    SectionKind.CAUSE -> R.string.create_hint_cause
    SectionKind.PROOF -> R.string.create_hint_proof
    SectionKind.MYTH -> R.string.create_hint_myth
    SectionKind.BELIEF -> R.string.create_hint_belief
    SectionKind.FACT -> R.string.create_hint_fact
    SectionKind.INSTEAD -> R.string.create_hint_instead
    SectionKind.MISTAKE -> R.string.create_hint_mistake
    SectionKind.BEFORE -> R.string.create_hint_before
    SectionKind.TURN -> R.string.create_hint_turn
    SectionKind.AFTER -> R.string.create_hint_after
    SectionKind.LESSON -> R.string.create_hint_lesson
    SectionKind.PROMISE -> R.string.create_hint_promise
    SectionKind.STEP -> R.string.create_hint_step
    SectionKind.REASON -> R.string.create_hint_reason
    SectionKind.EXAMPLE -> R.string.create_hint_example
    SectionKind.COUNTER -> R.string.create_hint_counter
    SectionKind.STANCE -> R.string.create_hint_stance
    SectionKind.CONCEPT -> R.string.create_hint_concept
    SectionKind.QUIZ -> R.string.create_hint_quiz
    SectionKind.RECAP -> R.string.create_hint_recap
    SectionKind.CHAPTER -> R.string.create_hint_chapter
    SectionKind.SLIDE -> R.string.create_hint_slide
    SectionKind.SUMMARY -> R.string.create_hint_summary
    SectionKind.CAPTION -> R.string.create_hint_caption
    SectionKind.CTA -> R.string.create_hint_cta
}

internal fun checkLabel(k: ScriptCheck): Int = when (k) {
    ScriptCheck.NO_HOOK -> R.string.create_check_no_hook
    ScriptCheck.LONG_HOOK -> R.string.create_check_long_hook
    ScriptCheck.TOO_LONG -> R.string.create_check_too_long
    ScriptCheck.TOO_SHORT -> R.string.create_check_too_short
    ScriptCheck.NO_CTA -> R.string.create_check_no_cta
    ScriptCheck.WORDY_SLIDE -> R.string.create_check_wordy_slide
    ScriptCheck.LONG_CAPTION -> R.string.create_check_long_caption
    ScriptCheck.NO_DATE -> R.string.create_check_no_date
}

/** "0:42", "12:05": minutes and seconds. */
internal fun clock(seconds: Int): String = String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60)

/** The mono readout at body size, for numbers inside rows. */
@Composable
internal fun inlineReadout(): TextStyle = AssistantType.Readout.copy(
    fontSize = MaterialTheme.typography.bodyLarge.fontSize,
    lineHeight = MaterialTheme.typography.bodyLarge.lineHeight,
    letterSpacing = MaterialTheme.typography.bodyLarge.letterSpacing,
)
