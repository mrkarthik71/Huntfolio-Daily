package app.assistant.ui.create

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.Platform
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.domain.engine.create.ScriptSection
import app.assistant.domain.engine.create.SectionKind
import app.assistant.domain.port.ContentStore
import app.assistant.domain.port.StudyStore
import app.assistant.domain.port.TimeSource
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

/**
 * One piece being written. Every change is kept in [draft] at once and saved a moment later, so the
 * creator never loses words and never has to press Save.
 */
@HiltViewModel
class ScriptViewModel @Inject constructor(
    private val store: ContentStore,
    private val time: TimeSource,
    study: StudyStore,
    saved: SavedStateHandle,
    @param:app.assistant.domain.port.ApplicationScope private val appScope: kotlinx.coroutines.CoroutineScope,
) : ViewModel() {
    private val startId: Long = saved.get<String>("id")?.toLongOrNull() ?: saved.get<Long>("id") ?: 0L
    private val startFormat: ContentFormat = saved.get<String>("format")?.let { f -> ContentFormat.entries.firstOrNull { it.name == f } } ?: ContentFormat.SHORT

    private val _draft = MutableStateFlow<ContentPiece?>(null)
    val draft: StateFlow<ContentPiece?> = _draft.asStateFlow()

    /** Subjects from the study plans, for exam explainers. */
    val subjects: StateFlow<List<StudyTopic>> = study.plans()
        .map { plans ->
            plans.flatMap { p -> p.subjects.filter { it.name.isNotBlank() }.map { StudyTopic(p.id, it.name) } }.distinctBy { it.subject.lowercase() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val today: LocalDate get() = time.today()

    private var saveJob: Job? = null
    private var deleted = false
    private var dirty = false

    init {
        viewModelScope.launch {
            _draft.value = if (startId > 0) {
                store.piece(startId).first()
            } else {
                val now = time.now()
                ContentPiece(
                    0, "", startFormat, ContentStage.IDEA, Platform.INSTAGRAM,
                    ScriptRules.template(
                        startFormat,
                    ),
                    "", null, null, createdAt = now, updatedAt = now,
                )
            }
        }
    }

    fun edit(change: (ContentPiece) -> ContentPiece) {
        val cur = _draft.value ?: return
        _draft.value = change(cur)
        dirty = true
        scheduleSave()
    }

    fun setTitle(t: String) = edit { it.copy(title = t.take(ScriptRules.TITLE_MAX)) }

    fun setSection(index: Int, text: String) = edit { p ->
        p.copy(sections = p.sections.mapIndexed { i, s -> if (i == index) s.copy(text = text.take(ScriptRules.SECTION_MAX)) else s })
    }

    fun addSection(kind: SectionKind) = edit { p ->
        // New parts go before the call to action and the caption, where they belong in a script.
        val at =
            p.sections.indexOfFirst { it.kind == SectionKind.CTA || it.kind == SectionKind.CAPTION || it.kind == SectionKind.OUTRO }.takeIf { it >= 0 }
                ?: p.sections.size
        p.copy(sections = p.sections.toMutableList().apply { add(at, ScriptSection(kind, "")) })
    }

    fun removeSection(index: Int) = edit { p -> p.copy(sections = p.sections.filterIndexed { i, _ -> i != index }) }

    fun setFormat(f: ContentFormat) = edit { ScriptRules.reformat(it, f) }

    fun setPlatform(pf: Platform) = edit { it.copy(platform = pf) }

    fun setStage(s: ContentStage) = edit { it.copy(stage = s, postedOn = if (s == ContentStage.POSTED) it.postedOn ?: time.today() else null) }

    fun setPublishOn(d: LocalDate?) = edit { it.copy(publishOn = d) }

    fun setNotes(n: String) = edit { it.copy(notes = n.take(ScriptRules.SECTION_MAX)) }

    fun setTopic(t: StudyTopic?) = edit { it.copy(studyPlanId = t?.planId, subject = t?.subject) }

    fun delete() {
        deleted = true
        saveJob?.cancel()
        val id = _draft.value?.id ?: return
        if (id > 0) viewModelScope.launch { store.delete(id) }
    }

    private fun scheduleSave() {
        saveJob?.cancel()
        saveJob = viewModelScope.launch {
            delay(SAVE_DELAY_MS)
            saveNow()
        }
    }

    private suspend fun saveNow() {
        val p = _draft.value ?: return
        if (deleted || !dirty) return
        dirty = false
        // An untouched new piece is not worth keeping.
        if (p.id == 0L && p.title.isBlank() && p.sections.all { it.text.isBlank() } && p.notes.isBlank()) return
        val toSave = p.copy(title = p.title.ifBlank { p.hook.lineSequence().firstOrNull().orEmpty().take(ScriptRules.TITLE_MAX) }, updatedAt = time.now())
        val id = store.save(toSave)
        if (p.id == 0L) _draft.value = _draft.value?.copy(id = id)
    }

    override fun onCleared() {
        // Leaving the screen: the last words are saved on the app's scope, which outlives this one.
        saveJob?.cancel()
        if (dirty && !deleted) appScope.launch { saveNow() }
    }

    private companion object {
        const val SAVE_DELAY_MS = 600L
        const val STOP_MS = 5_000L
    }
}
