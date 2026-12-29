package app.assistant.data.repo

import app.assistant.data.db.DbProvider
import app.assistant.data.db.entity.ContentPieceEntity
import app.assistant.data.db.entity.ContentPrefEntity
import app.assistant.data.db.entity.ContentSectionEntity
import app.assistant.domain.engine.create.ContentFormat
import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentPlan
import app.assistant.domain.engine.create.ContentStage
import app.assistant.domain.engine.create.Platform
import app.assistant.domain.engine.create.ScriptRules
import app.assistant.domain.engine.create.ScriptSection
import app.assistant.domain.engine.create.SectionKind
import app.assistant.domain.port.ContentStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Room-backed [ContentStore]. A piece's script is kept as ordered sections in its own table. */
class RoomContentStore @Inject constructor(private val holder: DbProvider) : ContentStore {
    private val dao get() = holder.database().contentDao()

    override fun pieces(): Flow<List<ContentPiece>> = combine(dao.pieces(), dao.sections()) { p, s -> join(p, s) }

    override fun piece(id: Long): Flow<ContentPiece?> = pieces().map { l -> l.firstOrNull { it.id == id } }

    override suspend fun piecesNow(): List<ContentPiece> = join(dao.piecesNow(), dao.sectionsNow())

    override suspend fun save(piece: ContentPiece): Long = dao.saveWithSections(
        ContentPieceEntity(
            piece.id,
            piece.title.trim().take(ScriptRules.TITLE_MAX),
            piece.format.name,
            piece.stage.name,
            piece.platform.name,
            piece.framework?.name,
            piece.notes.take(ScriptRules.SECTION_MAX),
            piece.publishOn?.toString(),
            piece.postedOn?.toString(),
            piece.studyPlanId,
            piece.subject?.take(ScriptRules.TITLE_MAX),
            piece.createdAt.toEpochMilli(),
            piece.updatedAt.toEpochMilli(),
        ),
        piece.sections.mapIndexed { i, s -> ContentSectionEntity(0, piece.id, i, s.kind.name, s.text.take(ScriptRules.SECTION_MAX)) },
    )

    override suspend fun setStage(id: Long, stage: ContentStage, postedOn: LocalDate?, now: Instant) =
        dao.setStage(id, stage.name, postedOn?.toString(), now.toEpochMilli())

    override suspend fun delete(id: Long) = dao.deleteWithSections(id)

    override fun weekGoal(): Flow<Int> = dao.weekGoal().map { (it ?: DEFAULT_GOAL).coerceIn(ContentPlan.GOAL_MIN, ContentPlan.GOAL_MAX) }

    override suspend fun setWeekGoal(goal: Int) = dao.savePref(ContentPrefEntity(1, goal.coerceIn(ContentPlan.GOAL_MIN, ContentPlan.GOAL_MAX)))

    private fun join(pieces: List<ContentPieceEntity>, sections: List<ContentSectionEntity>): List<ContentPiece> {
        val byPiece = sections.groupBy { it.pieceId }
        return pieces.mapNotNull { e ->
            val format = enumOrNull<ContentFormat>(e.format) ?: return@mapNotNull null
            ContentPiece(
                e.id,
                e.title,
                format,
                enumOrNull<ContentStage>(e.stage) ?: ContentStage.IDEA,
                enumOrNull<Platform>(e.platform) ?: Platform.OTHER,
                e.framework?.let { enumOrNull<app.assistant.domain.engine.create.Framework>(it) },
                byPiece[e.id].orEmpty().sortedBy { it.position }.mapNotNull { s -> enumOrNull<SectionKind>(s.kind)?.let { ScriptSection(it, s.text) } },
                e.notes,
                e.publishOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                e.postedOn?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                e.studyPlanId,
                e.subject,
                Instant.ofEpochMilli(e.createdAt),
                Instant.ofEpochMilli(e.updatedAt),
            )
        }
    }

    private inline fun <reified T : Enum<T>> enumOrNull(name: String): T? = runCatching { enumValueOf<T>(name) }.getOrNull()

    private companion object {
        const val DEFAULT_GOAL = 3
    }
}
