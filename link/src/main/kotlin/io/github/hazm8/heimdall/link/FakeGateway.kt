package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * A seeded in-memory [HermesGateway] for the v0.1 prototype.
 *
 * Deterministic by construction: the same seed produces the same Sessions and the
 * same fake transcripts, and changes are delivered to subscribers on the calling
 * thread. There is no polling and no clock to wait on, so UI and tests see the
 * effect of a call as soon as it returns.
 *
 * The mock data is always there, so the link is always [ConnectionState.Connected]
 * and never revoked: nothing here reconnects.
 */
class FakeGateway(
    private val now: () -> Long = System::currentTimeMillis,
    private val seedSize: Int = SEED_SESSIONS,
) : HermesGateway {
    private val link = MutableStateFlow<ConnectionState>(ConnectionState.Connected)

    override val connection: StateFlow<ConnectionState> = link.asStateFlow()

    override fun tryNow() = Unit

    private val sessions = LinkedHashMap<String, Session>()
    private val transcripts = LinkedHashMap<String, List<AgentMessage>>()
    private val listeners = mutableListOf<(Session) -> Unit>()

    init {
        repeat(seedSize) { index ->
            val id = sessionId(index)
            val seed = SEEDS[index % SEEDS.size]
            val status = SEED_STATUSES[index % SEED_STATUSES.size]
            // Each cycle of seeds is one block; a seed's parent must be inside its
            // own block, so cycle 2's Subagents attach to cycle 2's parents.
            val blockBase = index - (index % SEEDS.size)
            val title = if (index == 0) seed.title else "${seed.title} $index"
            val pendingApproval =
                if (status ==
                    SessionStatus.Waiting
                ) {
                    PendingApproval("approval-$index", executionGeneration = 1)
                } else {
                    null
                }
            val session =
                Session(
                    id = id,
                    title = title,
                    status = status,
                    preview = seed.preview,
                    lastActiveAt = now() - index * ACTIVITY_STEP_MS,
                    parentId = seed.parentIndex?.let { sessionId(blockBase + it) },
                    pendingApproval = pendingApproval,
                    project = seed.project,
                    profile = SEED_PROFILES[index % SEED_PROFILES.size],
                    demandsAttention = status.demandsAttention,
                )
            sessions[id] = session
            transcripts[id] = seed.transcript(now() - index * ACTIVITY_STEP_MS)
        }
    }

    override suspend fun listLiveSessions(): List<Session> = sessions.values.filter { it.status.isLive }

    override suspend fun listStoredSessions(): List<Session> = sessions.values.toList()

    override suspend fun resumeSession(sessionId: String): Session {
        val session = sessions[sessionId] ?: throw IllegalArgumentException("Unknown Session: $sessionId")
        return update(session.withStatus(SessionStatus.Working))
    }

    override suspend fun getTranscript(sessionId: String): TranscriptResult =
        transcripts[sessionId]
            ?.let { TranscriptResult.Read(it) }
            ?: TranscriptResult.Failed("Unknown Session: $sessionId")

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
        approval: PendingApproval,
        approve: Boolean,
    ): ApprovalResult {
        val session =
            sessions[sessionId]
                ?: return ApprovalResult(success = false, error = "Unknown Session: $sessionId")

        // shortcut: approving lets the agent carry on (Working); denying leaves it with
        // nothing to do (Idle). Hermes's own semantics arrive with the Bifrost adapter.
        val decided = if (approve) SessionStatus.Working else SessionStatus.Idle
        update(session.withStatus(decided).copy(pendingApproval = null))
        return ApprovalResult(success = true, approvalId = approval.promptId)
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

    /** One canned seed: a Project, a title, a preview and the Transcript to replay. */
    private class Seed(
        val project: String,
        val title: String,
        val preview: String,
        val parentIndex: Int? = null,
    ) {
        fun transcript(at: Long): List<AgentMessage> =
            listOf(
                AgentMessage(
                    id = "msg-$at-u",
                    role = AgentMessage.AgentRole.User,
                    content = "$title: get the next step moving",
                    timestamp = at,
                ),
                AgentMessage(
                    id = "msg-$at-a",
                    role = AgentMessage.AgentRole.Reasoning,
                    content = "Reading the project files and planning the change…",
                    timestamp = at + 1,
                ),
                AgentMessage(
                    id = "msg-$at-t",
                    role = AgentMessage.AgentRole.Tool,
                    content = "read_file src/main.py",
                    timestamp = at + 2,
                ),
                AgentMessage(
                    id = "msg-$at-t2",
                    role = AgentMessage.AgentRole.Tool,
                    content = "patch src/main.py (+18 −2)",
                    timestamp = at + 3,
                ),
                AgentMessage(
                    id = "msg-$at-o",
                    role = AgentMessage.AgentRole.Agent,
                    content = preview,
                    timestamp = at + 4,
                ),
            )
    }

    private companion object {
        /** Ten sessions per seed cycle, so every status is visible on the Dashboard. */
        const val SEED_SESSIONS = 10

        /** Profiles the mock Sessions run under; the Transcript stub names the agent by one. */
        val SEED_PROFILES = listOf("default", "bambi", "pandora")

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

        /**
         * The Dashboard's cast: three Projects with parents and Subagents, in mockup
         * order. Statuses cycle over [SEED_STATUSES], so a seed's status depends on
         * which slot it lands in.
         */
        val SEEDS =
            listOf(
                Seed("Bambi", "Companion voice pipeline", "\$ pytest tests/test_blend.py … 14 passed"),
                Seed(
                    "Bambi",
                    "Goonchive backend",
                    "Approval requested: run `pip install fastapi-limiter`",
                    parentIndex = 0,
                ),
                Seed("Bambi", "Android share intent", "Built app-debug.apk (4.1 MB)", parentIndex = 0),
                Seed("Daughters of Eden", "Chapter 3 draft", "Ready for Prompt"),
                Seed("Hades", "Service migration", "rsync: connection refused (100.91.40.62)"),
            )
    }
}
