package app.assistant.data.repo

import app.assistant.data.db.DbProvider
import app.assistant.data.db.entity.CompanionPrefEntity
import app.assistant.data.db.entity.ThreadPostEntity
import app.assistant.domain.engine.companion.MessageDraft
import app.assistant.domain.engine.companion.PostKind
import app.assistant.domain.engine.companion.PostState
import app.assistant.domain.engine.companion.ThreadPost
import app.assistant.domain.port.CompanionStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Room-backed [CompanionStore]. Posts hold titles, short text and ids; never message text from other apps. */
class RoomCompanionStore @Inject constructor(private val holder: DbProvider) : CompanionStore {
    private val dao get() = holder.database().companionDao()

    override fun posts(): Flow<List<ThreadPost>> = dao.posts().map { l -> l.mapNotNull(::toDomain) }

    override suspend fun offer(posts: List<ThreadPost>): List<ThreadPost> = posts.mapNotNull { p ->
        val id = dao.insert(
            ThreadPostEntity(
                0,
                p.refKey.take(REF),
                p.kind.name,
                p.createdAt.toEpochMilli(),
                p.title.take(TITLE),
                p.body.take(BODY),
                p.route?.take(REF),
                p.draft?.to?.take(TITLE),
                p.draft?.text?.take(BODY),
                p.state.name,
                p.snoozedUntil?.toString(),
            ),
        )
        if (id > 0) p.copy(id = id) else null
    }

    override suspend fun setState(id: Long, state: PostState) = dao.setState(id, state.name)

    override suspend fun snooze(id: Long, until: LocalDate) = dao.snooze(id, until.toString())

    override fun draftsOn(): Flow<Boolean> = dao.draftsOn().map { it ?: false }

    override suspend fun setDraftsOn(on: Boolean) = dao.savePref(CompanionPrefEntity(1, on))

    override suspend fun prune(before: Instant) = dao.prune(before.toEpochMilli())

    private fun toDomain(e: ThreadPostEntity): ThreadPost? {
        val kind = runCatching { PostKind.valueOf(e.kind) }.getOrNull() ?: return null
        val state = runCatching { PostState.valueOf(e.state) }.getOrNull() ?: return null
        val draft = if (e.draftTo != null && e.draftText != null) MessageDraft(e.draftTo, e.draftText) else null
        return ThreadPost(
            e.id,
            e.refKey,
            kind,
            Instant.ofEpochMilli(e.createdAt),
            e.title,
            e.body,
            e.route,
            draft,
            state,
            e.snoozedUntil?.let(LocalDate::parse),
        )
    }

    private companion object {
        const val REF = 200
        const val TITLE = 120
        const val BODY = 1_000
    }
}
