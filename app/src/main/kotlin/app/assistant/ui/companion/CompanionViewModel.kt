package app.assistant.ui.companion

import androidx.lifecycle.viewModelScope
import app.assistant.domain.engine.companion.PostState
import app.assistant.domain.engine.companion.ThreadPost
import app.assistant.domain.model.NotificationType
import app.assistant.domain.port.CompanionAgent
import app.assistant.domain.port.CompanionStore
import app.assistant.domain.port.TimeSource
import app.assistant.ui.life.LifeViewModel
import app.assistant.ui.life.NotifySwitch
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The Apex thread on the Ask screen: what the companion posted, and its two switches. */
@HiltViewModel
class CompanionViewModel @Inject constructor(
    private val store: CompanionStore,
    private val agent: CompanionAgent,
    private val time: TimeSource,
    notify: NotifySwitch,
) : LifeViewModel(notify, NotificationType.COMPANION) {
    val posts: StateFlow<List<ThreadPost>> = store.posts()
        .map { all -> all.filter { it.visibleOn(time.today()) }.sortedBy { it.createdAt } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())

    val draftsOn: StateFlow<Boolean> = store.draftsOn().stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), false)

    init {
        // Opening Ask is a good moment to look again; the worker covers the rest of the day.
        viewModelScope.launch { agent.runNow() }
    }

    fun done(id: Long) = set(id, PostState.DONE)

    fun dismiss(id: Long) = set(id, PostState.DISMISSED)

    fun snooze(id: Long) {
        viewModelScope.launch { store.snooze(id, time.today().plusDays(1)) }
    }

    fun setDrafts(on: Boolean) {
        viewModelScope.launch {
            store.setDraftsOn(on)
            agent.runNow()
        }
    }

    private fun set(id: Long, state: PostState) {
        viewModelScope.launch { store.setState(id, state) }
    }

    private companion object {
        const val STOP_MS = 5_000L
    }
}
