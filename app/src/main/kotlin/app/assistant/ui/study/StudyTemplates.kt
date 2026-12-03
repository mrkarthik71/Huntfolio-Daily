package app.assistant.ui.study

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import app.assistant.R
import app.assistant.domain.engine.study.ExamKind
import app.assistant.domain.engine.study.SlotKind
import app.assistant.domain.engine.study.StudyPhase
import app.assistant.domain.engine.study.StudySlot

/** A ready-made plan: subjects with weights, the daily habit and the usual hours. Names are string resources. */
data class StudyTemplate(
    val kind: ExamKind,
    @StringRes val label: Int,
    val subjects: List<Pair<Int, Int>>,
    @StringRes val daily: Int?,
    val dailyMinutes: Int,
    val hours: Int,
)

val STUDY_TEMPLATES = listOf(
    StudyTemplate(
        ExamKind.UPSC,
        R.string.study_t_upsc,
        listOf(
            R.string.study_s_polity to 3,
            R.string.study_s_modern_history to 2,
            R.string.study_s_ancient_history to 1,
            R.string.study_s_art_culture to 1,
            R.string.study_s_geography to 3,
            R.string.study_s_economy to 3,
            R.string.study_s_environment to 2,
            R.string.study_s_science_tech to 2,
            R.string.study_s_ir to 1,
            R.string.study_s_ethics to 2,
            R.string.study_s_essay to 1,
            R.string.study_s_csat to 1,
            R.string.study_s_optional to 4,
        ),
        R.string.study_d_newspaper,
        60,
        8,
    ),
    StudyTemplate(
        ExamKind.NEET,
        R.string.study_t_neet,
        listOf(
            R.string.study_s_physics to 3,
            R.string.study_s_physical_chem to 1,
            R.string.study_s_organic_chem to 1,
            R.string.study_s_inorganic_chem to 1,
            R.string.study_s_botany to 3,
            R.string.study_s_zoology to 3,
        ),
        R.string.study_d_ncert,
        45,
        8,
    ),
    StudyTemplate(
        ExamKind.JEE,
        R.string.study_t_jee,
        listOf(R.string.study_s_physics to 3, R.string.study_s_chemistry to 3, R.string.study_s_maths to 4),
        R.string.study_d_problems,
        45,
        8,
    ),
    StudyTemplate(ExamKind.COLLEGE, R.string.study_t_college, emptyList(), null, 0, 3),
    StudyTemplate(ExamKind.CUSTOM, R.string.study_t_custom, emptyList(), null, 0, 4),
)

fun templateOf(kind: ExamKind): StudyTemplate = STUDY_TEMPLATES.first { it.kind == kind }

@Composable
fun hm(minutes: Int): String {
    val h = minutes / MINUTES_IN_HOUR
    val m = minutes % MINUTES_IN_HOUR
    return when {
        h == 0 -> stringResource(R.string.study_m, m)
        m == 0 -> stringResource(R.string.study_h, h)
        else -> stringResource(R.string.study_hm, h, m)
    }
}

@Composable
fun phaseLabel(p: StudyPhase): String = stringResource(
    when (p) {
        StudyPhase.LEARN -> R.string.study_phase_learn
        StudyPhase.REVISE -> R.string.study_phase_revise
        StudyPhase.MOCK -> R.string.study_phase_mock
    },
)

@Composable
fun slotLabel(s: StudySlot): String = when (s.kind) {
    SlotKind.STUDY, SlotKind.DAILY -> s.subject.orEmpty()
    SlotKind.REVISE -> s.subject?.let { stringResource(R.string.study_slot_revise, it) } ?: stringResource(R.string.study_slot_revise_weak)
    SlotKind.MOCK -> stringResource(R.string.study_slot_mock)
    SlotKind.WEEKLY_REVIEW -> stringResource(R.string.study_slot_weekly)
}

const val MINUTES_IN_HOUR = 60
