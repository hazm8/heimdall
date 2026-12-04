package io.github.hazm8.heimdall.core

import kotlinx.serialization.Serializable

/**
 * A request from Hermes for the user to allow or deny a sensitive action,
 * such as running a command. See GLOSSARY.md:Approval.
 *
 * Notes:
 * - This is a thin mapping layer over Hermes's hermes-gateway-v1 interface.
 * - For v0.1, all fields are derived from the approval.pending RPC response.
 * - The Session that owns this Approval is tracked separately (e.g. in the UI).
 */
@Serializable
data class Approval(
    /** Unique approval ID from Hermes. */
    val id: String,
    /** The action the user must approve or deny. */
    val command: String,
    /** Short description of the action, if Hermes provides one. */
    val description: String? = null,
    /** The Session this Approval belongs to. */
    val sessionId: String,
    /** When the Approval was created. */
    val createdAt: Long,
    /** Hermes's current state for this approval. */
    val status: ApprovalStatus = ApprovalStatus.Pending,
) {
    /**
     * True when the user must decide.
     *
     * shortcut: mirrors ApprovalStatus.demandsUserAction.
     */
    fun demandsUserAction(): Boolean = status == ApprovalStatus.Pending
}

/**
 * The Approval a Session is waiting on, named the way the session authority answers it.
 *
 * `approval.respond` identifies a pending Approval by `prompt_id` *within* the
 * `execution_generation` that raised it, and refuses a prompt named under a stale
 * generation. So the two travel together: an id alone cannot answer anything.
 */
@Serializable
data class PendingApproval(
    /** The authority's id for this prompt; `CanonicalPendingPrompt.prompt_id`. */
    val promptId: String,
    /** The execution that raised it; a later generation means this prompt is gone. */
    val executionGeneration: Long,
)
