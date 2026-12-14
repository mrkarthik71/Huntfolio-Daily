package app.assistant.domain.port

import app.assistant.domain.engine.companion.PostState
import app.assistant.domain.engine.companion.ThreadPost
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** The Apex thread: posts the companion made, newest last, and its two switches. */
interface CompanionStore {
    fun posts(): Flow<List<ThreadPost>>

    /** Adds the posts whose refKey is new and returns only those. */
    suspend fun offer(posts: List<ThreadPost>): List<ThreadPost>

    suspend fun setState(id: Long, state: PostState)

    suspend fun snooze(id: Long, until: LocalDate)

    /** "Prepare messages for me": birthday wishes, payment reminders, catch-ups. Off until the User turns it on. */
    fun draftsOn(): Flow<Boolean>

    suspend fun setDraftsOn(on: Boolean)

    /** Drops posts made before [before]. */
    suspend fun prune(before: Instant)
}
