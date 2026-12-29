package app.assistant.domain.port

import app.assistant.domain.engine.create.ContentPiece
import app.assistant.domain.engine.create.ContentStage
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import java.time.LocalDate

/** The creator's ideas, scripts and posting plan. Everything stays on the phone. */
interface ContentStore {
    fun pieces(): Flow<List<ContentPiece>>

    fun piece(id: Long): Flow<ContentPiece?>

    suspend fun piecesNow(): List<ContentPiece>

    /** Saves the piece and its script; returns its id. */
    suspend fun save(piece: ContentPiece): Long

    suspend fun setStage(id: Long, stage: ContentStage, postedOn: LocalDate?, now: Instant)

    suspend fun delete(id: Long)

    /** Posts per week the creator is aiming for. */
    fun weekGoal(): Flow<Int>

    suspend fun setWeekGoal(goal: Int)
}
