package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.link.protocol.SessionActiveItem
import io.github.hazm8.heimdall.link.protocol.SessionListRow
import io.github.hazm8.heimdall.link.protocol.TranscriptMessage

// hermes-gateway-v1 rows to domain types.
//
// Kept beside BifrostConnection rather than inside it: the mapping is the one place to
// read, and the one place to change when Hermes moves a field.

/** `session.active_list`'s status word as a domain Session Status. A word we do not know is Idle. */
internal fun liveStatus(wire: String): SessionStatus =
    when (wire) {
        "waiting" -> SessionStatus.Waiting
        "working", "streaming", "starting", "resuming" -> SessionStatus.Working
        else -> SessionStatus.Idle
    }

/**
 * A stored Session, with the live row tracking it, any status this connection already
 * decided, the Approval Hermes is waiting on it for, and the Project `projects.tree`
 * places it in.
 *
 * A pending Approval outranks both: it is the only thing that makes an answer possible,
 * and `session.active_list` reports the Session as `waiting` while it pends without ever
 * naming the request. See [BifrostConnection] for where that Approval comes from.
 *
 * `session.list` carries no Project, parent or Profile: the Project comes from the tree
 * Bifrost was asked for alongside the listing, and a Session the tree does not claim keeps
 * [project] null (the Dashboard's "No Project" group).
 *
 * shortcut: parent and Profile stay empty until Bifrost exposes the live tree, and a
 * stored Session with no live row reads as Idle rather than Done.
 */
internal fun SessionListRow.toSession(
    active: SessionActiveItem?,
    decided: SessionStatus?,
    pendingApproval: PendingApproval? = null,
    project: String?,
): Session {
    val status =
        when {
            pendingApproval != null -> SessionStatus.Waiting
            decided != null -> decided
            else -> active?.status?.let(::liveStatus) ?: SessionStatus.Idle
        }
    return Session(
        id = id,
        title = title.ifBlank { id },
        status = status,
        preview = preview.ifBlank { null },
        lastActiveAt = (active?.lastActive ?: startedAt).toLong(),
        pendingApproval = pendingApproval,
        project = project,
        profile = "default",
        demandsAttention = status.demandsAttention,
    )
}

/** One Transcript row. A tool or reasoning row keeps its words in `text` or `reasoning`. */
internal fun TranscriptMessage.toAgentMessage(index: Int): AgentMessage =
    AgentMessage(
        id = rowId?.let { "row-$it" } ?: "row-$index",
        role = role.toAgentRole(spoken = text != null),
        content = text ?: reasoning.orEmpty(),
        timestamp = (timestamp ?: 0.0).toLong(),
    )

/** An assistant row with no words of its own is reasoning; Hermes labels nothing else this way. */
private fun String.toAgentRole(spoken: Boolean): AgentMessage.AgentRole =
    when (lowercase()) {
        "user" -> AgentMessage.AgentRole.User
        "tool" -> AgentMessage.AgentRole.Tool
        "assistant" -> if (spoken) AgentMessage.AgentRole.Agent else AgentMessage.AgentRole.Reasoning
        else -> AgentMessage.AgentRole.Agent
    }
