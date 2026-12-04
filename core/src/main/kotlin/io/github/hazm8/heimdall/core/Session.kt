package io.github.hazm8.heimdall.core

import kotlinx.serialization.Serializable

/**
 * One Hermes conversation and the work it drives. Lives on the PC, cached on the Thor.
 *
 * Session overview data and the live Transcript stream are separate. The Dashboard
 * never needs a Transcript. See ARCHITECTURE.md:core.
 *
 * Notes:
 * - This is a thin mapping layer over Hermes's hermes-gateway-v1 interface.
 * - Field:source maps to the Hermes RPC that provides it.
 * - Where Hermes lacks a field, we derive it locally (marked with `shortcut:`).
 */
@Serializable
data class Session(
    /** Unique session ID as returned by Hermes. */
    val id: String,
    /** Human-readable title. From Hermes's session.create or session.info. */
    val title: String,
    /** Current status: Idle, Working, Waiting, Done, or Error. */
    val status: SessionStatus,
    /** Short preview of the latest agent message. Hermes provides this cheaply. */
    val preview: String? = null,
    /** Last activity timestamp from Hermes; a coarse proxy for "last updated". */
    val lastActiveAt: Long? = null,
    /** Parent session ID for subagents. Opaque to the UI. */
    val parentId: String? = null,
    /** The Approval this Session is waiting on, if any. Hermes may queue several; we show the oldest. */
    val pendingApproval: PendingApproval? = null,
    /** The Project this Session belongs to, as `projects.tree` places it. Null when no Project claims it. */
    val project: String? = null,
    /** The Hermes Profile running this Session; the Transcript stub names the agent by it. */
    val profile: String = "default",
    /** Computed: whether this Session deserves the user's eyes. */
    val demandsAttention: Boolean,
) {
    init {
        // Enforce the Attention rule: Waiting or Error always demand attention.
        require(
            demandsAttention == (status == SessionStatus.Waiting || status == SessionStatus.Error),
        ) { "demandsAttention must match status" }
    }

    /**
     * The same Session in a new status, with Attention recomputed.
     *
     * Adapters must not copy `status` on its own: the constructor requires
     * `demandsAttention` to match the status, so a status-only copy throws.
     */
    fun withStatus(newStatus: SessionStatus): Session =
        copy(status = newStatus, demandsAttention = newStatus.demandsAttention)

    /**
     * Derived from Hermes's status and subagent roster.
     *
     * shortcut: uses status==idle after Working to signal Done.
     * shortcut: Error is inferred from a failed turn's message.complete while attached.
     *
     * Upgrade path: ask Hermes for an explicit "completed" or "failed" event in a later map.
     */
    fun isDone(): Boolean = status == SessionStatus.Done

    /**
     * A Session is Working if it is actively thinking or running tools.
     *
     * shortcut: Hermes's "running" flag is narrow (only while an admission is started).
     * We use Working as a broader "has work in progress" state.
     */
    fun isWorking(): Boolean = status == SessionStatus.Working

    /**
     * Waiting means blocked on the user: Approval, clarify, sudo, or secret.
     */
    fun isBlocked(): Boolean = status == SessionStatus.Waiting

    /**
     * Idle means alive but nothing to do until the next Prompt.
     */
    fun isIdle(): Boolean = status == SessionStatus.Idle
}
