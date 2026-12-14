package app.assistant.domain.port

/** Runs the companion once: reads the stores, posts what needs the User, and notifies if it should. */
fun interface CompanionAgent {
    suspend fun runNow()
}
