package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus

/**
 * A seeded in-memory [HermesGateway] for the v0.1 prototype.
 *
 * Deterministic by construction: the same seed produces the same Sessions and the
 * same fake transcripts, and changes are delivered to subscribers on the calling
 * thread. There is no polling and no clock to wait on, so UI and tests see the
 * effect of a call as soon as it returns.
 *
 * shortcut: transcripts are one canned agent message per Session; real Transcripts
 * arrive over Bifrost.
 */
class FakeGateway(
    private val now: () -> Long = System::currentTimeMillis,
    private val seedSize: Int = SEED_SESSIONS,
) : HermesGateway {
    private val sessions = LinkedHashMap<String, Session>()
    private val transcripts = LinkedHashMap<String, List<AgentMessage>>()
    private val listeners = mutableListOf<(Session) -> Unit>()

    init {
        repeat(seedSize) { index ->
            val id = sessionId(index)
            val status = SEED_STATUSES[index % SEED_STATUSES.size]
            val session =
                Session(
                    id = id,
                    title = if (index == 0) "Plan Heimdall project groundwork" else "Session $index",
                    status = status,
                    preview = "Mock output for session $index",
                    lastActiveAt = now() - index * ACTIVITY_STEP_MS,
                    approvalId = if (status == SessionStatus.Waiting) "approval-$index" else null,
                    demandsAttention = status.demandsAttention,
                )
            sessions[id] = session
            transcripts[id] =
                listOf(
                    AgentMessage(
                        id = "msg-$index-0",
                        role = AgentMessage.AgentRole.Agent,
                        content = "Hello, I'm session $index",
                        timestamp = now() - index * ACTIVITY_STEP_MS,
                    ),
                )
        }
    }

    override suspend fun listLiveSessions(): List<Session> = sessions.values.filter { it.status.isLive }

    override suspend fun listStoredSessions(): List<Session> = sessions.values.toList()

    override suspend fun resumeSession(sessionId: String): Session {
        val session = sessions[sessionId] ?: throw IllegalArgumentException("Unknown Session: $sessionId")
        return update(session.withStatus(SessionStatus.Working))
    }

    override suspend fun getTranscript(sessionId: String): List<AgentMessage> = transcripts[sessionId].orEmpty()

    override suspend fun sendPrompt(
        sessionId: String,
        prompt: String,
    ): PromptResult {
        val session =
            sessions[sessionId]
                ?: return PromptResult(success = false, error = "Unknown Session: $sessionId")

        val messageId = "msg-prompt-$sessionId"
        transcripts[sessionId] =
            transcripts[sessionId].orEmpty() +
            AgentMessage(
                id = messageId,
                role = AgentMessage.AgentRole.User,
                content = prompt,
                timestamp = now(),
            )
        update(session.withStatus(SessionStatus.Working))
        return PromptResult(success = true, messageId = messageId)
    }

    override suspend fun interruptSession(sessionId: String) {
        sessions[sessionId]?.let { update(it.withStatus(SessionStatus.Idle)) }
    }

    override suspend fun answerApproval(
        sessionId: String,
        approvalId: String,
        approve: Boolean,
    ): ApprovalResult {
        val session =
            sessions[sessionId]
                ?: return ApprovalResult(success = false, error = "Unknown Session: $sessionId")

        // shortcut: approving lets the agent carry on (Working); denying leaves it with
        // nothing to do (Idle). Hermes's own semantics arrive with the Bifrost adapter.
        val decided = if (approve) SessionStatus.Working else SessionStatus.Idle
        update(session.withStatus(decided).copy(approvalId = null))
        return ApprovalResult(success = true, approvalId = approvalId)
    }

    override suspend fun subscribeToChanges(onChange: (Session) -> Unit): () -> Unit {
        listeners += onChange
        return { listeners -= onChange }
    }

    private fun update(session: Session): Session {
        sessions[session.id] = session
        // Copy first: a listener may unsubscribe while being notified.
        listeners.toList().forEach { it(session) }
        return session
    }

    private fun sessionId(index: Int): String = "fake-$index"

    private companion object {
        /** Five sessions per status, so every status is visible on the Dashboard. */
        const val SEED_SESSIONS = 10

        /** Spacing between seeded activity timestamps. */
        const val ACTIVITY_STEP_MS = 1_000L

        val SEED_STATUSES =
            listOf(
                SessionStatus.Idle,
                SessionStatus.Working,
                SessionStatus.Waiting,
                SessionStatus.Done,
                SessionStatus.Error,
            )
    }
}
