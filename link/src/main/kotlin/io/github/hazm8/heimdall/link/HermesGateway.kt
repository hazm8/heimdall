package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Session
import kotlinx.coroutines.flow.StateFlow

/**
 * The connection to Hermes, as the UI needs it.
 *
 * Two adapters share this seam: [FakeGateway] for the v0.1 mock data, and a
 * Bifrost adapter speaking `hermes-gateway-v1` (ADR-0001). Callers never see the
 * wire protocol; every method answers in domain terms.
 *
 * Adapters report expected failures as values, not exceptions: an unknown Session
 * comes back as a failed [PromptResult] or [ApprovalResult]. [resumeSession] is the
 * exception because it returns a Session, and there is no Session to return for an
 * id Hermes does not know.
 *
 * Every adapter must pass `HermesGatewayContract`. See ARCHITECTURE.md:link.
 */
interface HermesGateway {
    /**
     * What the link is doing, so the screens can say so: Connecting on the first
     * dial, Connected once the socket is up, Reconnecting while a lost socket is
     * replaced, NotConnected when it never came up or the Device was revoked.
     *
     * The adapter owns the socket, and therefore owns this story; the UI never
     * guesses from a failed call whether the link is alive.
     */
    val connection: StateFlow<ConnectionState>

    /**
     * Dial now, resetting the backoff. The user's "Try now"; harmless while Connected.
     */
    fun tryNow()

    /** The Sessions still open to work: Idle, Working or Waiting. */
    suspend fun listLiveSessions(): List<Session>

    /** Every Session Heimdall knows about, including Done and Error. */
    suspend fun listStoredSessions(): List<Session>

    /**
     * Mark a stored Session Working and attach to its live feed.
     *
     * @throws IllegalArgumentException when Hermes refuses the resume; the message is
     * Hermes's own reason (an id it does not know answers `not_found`).
     */
    suspend fun resumeSession(sessionId: String): Session

    /**
     * Read the Session's Transcript, oldest entry first.
     *
     * An empty [TranscriptResult.Read] is a fact about the Session: it really has no
     * rows. A read that did not happen is [TranscriptResult.Failed], carrying the PC's
     * own reason — the two must never be confused, or a dead link looks like an empty
     * Session (issue #58).
     */
    suspend fun getTranscript(sessionId: String): TranscriptResult

    /** Send a Prompt to a Session. */
    suspend fun sendPrompt(
        sessionId: String,
        prompt: String,
    ): PromptResult

    /** Ask Hermes to stop the Session's current work. Unknown ids are ignored. */
    suspend fun interruptSession(sessionId: String)

    /**
     * Approve or deny a pending Approval for a Session.
     *
     * [approval] is the Approval's identity, not just its id: the session authority
     * answers a prompt only within the execution generation that raised it.
     */
    suspend fun answerApproval(
        sessionId: String,
        approval: PendingApproval,
        approve: Boolean,
    ): ApprovalResult

    /**
     * Observe Sessions as they change.
     *
     * @return a function that stops the subscription. Calling it twice is harmless.
     */
    suspend fun subscribeToChanges(onChange: (Session) -> Unit): () -> Unit
}

/** The outcome of [HermesGateway.getTranscript]. */
sealed interface TranscriptResult {
    /** The rows read, oldest first. Empty means the Session really has none. */
    data class Read(
        val messages: List<AgentMessage>,
    ) : TranscriptResult

    /**
     * The read did not happen.
     *
     * @property reason the PC's own words, verbatim: never a paraphrase.
     */
    data class Failed(
        val reason: String,
    ) : TranscriptResult
}

/** The outcome of [HermesGateway.sendPrompt]. */
data class PromptResult(
    val success: Boolean,
    val messageId: String? = null,
    val error: String? = null,
)

/** The outcome of [HermesGateway.answerApproval]. */
data class ApprovalResult(
    val success: Boolean,
    val approvalId: String? = null,
    val error: String? = null,
)
