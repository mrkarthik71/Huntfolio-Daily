package app.assistant.ui.create

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import app.assistant.R
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.Platform
import app.assistant.domain.engine.create.ScriptCheck
import app.assistant.domain.engine.create.SectionKind
import app.assistant.ui.designsystem.AssistantType

internal fun formatLabel(f: ContentFormat): Int = when (f) {
    ContentFormat.SHORT -> R.string.create_fmt_short
    ContentFormat.LONG -> R.string.create_fmt_long
    ContentFormat.POST -> R.string.create_fmt_post
    ContentFormat.CAROUSEL -> R.string.create_fmt_carousel
    ContentFormat.STUDY -> R.string.create_fmt_study
}

internal fun stageLabel(s: ContentStage): Int = when (s) {
    ContentStage.IDEA -> R.string.create_stage_idea
    ContentStage.SCRIPT -> R.string.create_stage_script
    ContentStage.READY -> R.string.create_stage_ready
    ContentStage.FILMED -> R.string.create_stage_filmed
    ContentStage.EDITED -> R.string.create_stage_edited
    ContentStage.POSTED -> R.string.create_stage_posted
}

internal fun platformLabel(p: Platform): Int = when (p) {
    Platform.INSTAGRAM -> R.string.create_pf_instagram
    Platform.YOUTUBE -> R.string.create_pf_youtube
    Platform.LINKEDIN -> R.string.create_pf_linkedin
    Platform.X -> R.string.create_pf_x
    Platform.OTHER -> R.string.create_pf_other
}

internal fun sectionLabel(k: SectionKind): Int = when (k) {
    SectionKind.HOOK -> R.string.create_sec_hook
    SectionKind.SETUP -> R.string.create_sec_setup
    SectionKind.POINT -> R.string.create_sec_point
    SectionKind.STORY -> R.string.create_sec_story
    SectionKind.INTRO -> R.string.create_sec_intro
    SectionKind.CHAPTER -> R.string.create_sec_chapter
    SectionKind.OUTRO -> R.string.create_sec_outro
    SectionKind.SLIDE -> R.string.create_sec_slide
    SectionKind.CAPTION -> R.string.create_sec_caption
    SectionKind.CONCEPT -> R.string.create_sec_concept
    SectionKind.EXAMPLE -> R.string.create_sec_example
    SectionKind.MISTAKE -> R.string.create_sec_mistake
    SectionKind.QUIZ -> R.string.create_sec_quiz
    SectionKind.RECAP -> R.string.create_sec_recap
    SectionKind.CTA -> R.string.create_sec_cta
}

/** A one-line prompt inside an empty section, so the template teaches as it goes. */
internal fun sectionHint(k: SectionKind): Int = when (k) {
    SectionKind.HOOK -> R.string.create_hint_hook
    SectionKind.SETUP -> R.string.create_hint_setup
    SectionKind.POINT -> R.string.create_hint_point
    SectionKind.STORY -> R.string.create_hint_story
    SectionKind.INTRO -> R.string.create_hint_intro
    SectionKind.CHAPTER -> R.string.create_hint_chapter
    SectionKind.OUTRO -> R.string.create_hint_outro
    SectionKind.SLIDE -> R.string.create_hint_slide
    SectionKind.CAPTION -> R.string.create_hint_caption
    SectionKind.CONCEPT -> R.string.create_hint_concept
    SectionKind.EXAMPLE -> R.string.create_hint_example
    SectionKind.MISTAKE -> R.string.create_hint_mistake
    SectionKind.QUIZ -> R.string.create_hint_quiz
    SectionKind.RECAP -> R.string.create_hint_recap
    SectionKind.CTA -> R.string.create_hint_cta
}

internal fun checkLabel(c: ScriptCheck): Int = when (c) {
    ScriptCheck.NO_HOOK -> R.string.create_check_no_hook
    ScriptCheck.LONG_HOOK -> R.string.create_check_long_hook
    ScriptCheck.TOO_SHORT -> R.string.create_check_short
    ScriptCheck.TOO_LONG -> R.string.create_check_long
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
