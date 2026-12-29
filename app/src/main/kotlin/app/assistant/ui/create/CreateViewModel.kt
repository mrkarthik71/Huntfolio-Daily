package app.assistant.ui.create

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentPlan
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.ContentWeek
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.domain.engine.study.StudyPlanner
import app.assistant.domain.port.ContentStore
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TimeSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/** An exam topic from today's study plan that could become an explainer. */
data class StudyTopic(val planId: Long, val subject: String)

data class CreateUi(
    val today: LocalDate = LocalDate.of(2026, 1, 1),
    val pieces: List<ContentPiece> = emptyList(),
    val week: ContentWeek = ContentWeek(3, 0, 0, 0, emptyList()),
    val due: List<ContentPiece> = emptyList(),
    val topics: List<StudyTopic> = emptyList(),
    val loaded: Boolean = false,
) {
    val byStage: Map<ContentStage, List<ContentPiece>> get() = ContentPlan.byStage(pieces)
}

@HiltViewModel
class CreateViewModel @Inject constructor(private val store: ContentStore, private val time: TimeSource, study: StudyStore) : ViewModel() {
    val ui: StateFlow<CreateUi> = combine(store.pieces(), store.weekGoal(), study.plans()) { pieces, goal, plans ->
        val today = time.today()
        val made = pieces.mapNotNull { it.subject?.lowercase() }.toSet()
        val topics = plans.flatMap { p ->
            StudyPlanner.day(p, today).slots.mapNotNull { s -> s.subject?.takeIf { it.isNotBlank() }?.let { StudyTopic(p.id, it) } }
        }.distinctBy { it.subject.lowercase() }.filter { it.subject.lowercase() !in made }.take(TOPICS)
        CreateUi(
            today,
            pieces,
            ContentPlan.week(pieces, today, goal),
            (ContentPlan.overdue(pieces, today) + ContentPlan.dueToday(pieces, today)),
            topics,
            loaded = true,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), CreateUi())

    fun addIdea(text: String, format: ContentFormat) {
        val p = ScriptRules.idea(text, format, time.now()) ?: return
        viewModelScope.launch { store.save(p) }
    }

    fun addTopic(topic: StudyTopic, title: String) {
        val p = ScriptRules.idea(title, ContentFormat.STUDY, time.now())?.copy(studyPlanId = topic.planId, subject = topic.subject) ?: return
        viewModelScope.launch { store.save(p) }
    }

    /** Moves a piece one stage on; posting stamps today's date. */
    fun advance(p: ContentPiece) {
        val next = ScriptRules.next(p.format, p.stage) ?: return
        viewModelScope.launch { store.setStage(p.id, next, if (next == ContentStage.POSTED) time.today() else null, time.now()) }
    }

    fun setGoal(goal: Int) {
        viewModelScope.launch { store.setWeekGoal(goal) }
    }

    private companion object {
        const val STOP_MS = 5_000L
        const val TOPICS = 4
    }
}
