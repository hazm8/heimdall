package io.github.hazm8.heimdall.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.link.HermesGateway
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/**
 * All mock-data UI state for both screens, driven by one [HermesGateway].
 *
 * The Selection is our own state (no Compose focus), moved by the D-pad and touch;
 * Focus Mode is a full replacement of the Dashboard on the top screen and the
 * Selection survives the round trip. The Action Deck reads and acts on the same
 * state, so the two screens always agree.
 */
class HeimdallAppState(
    private val gateway: HermesGateway,
    private val scope: CoroutineScope,
) {
    var sessions by mutableStateOf<List<Session>>(emptyList())
        private set
    var transcripts by mutableStateOf<Map<String, List<AgentMessage>>>(emptyMap())
        private set

    /** The one Session the Action Deck acts on. See GLOSSARY.md:Selection. */
    var selectionId by mutableStateOf<String?>(null)
        private set

    /** Which of the two top-screen views is showing. See GLOSSARY.md:Focus Mode. */
    var screen by mutableStateOf(Screen.Dashboard)
        private set

    init {
        scope.launch {
            sessions = gateway.listStoredSessions()
            if (selectionId == null) selectionId = sessions.firstOrNull()?.id
            gateway.subscribeToChanges { changed -> onSessionChanged(changed) }
        }
    }

    /** Every Session demanding the user's eyes. See GLOSSARY.md:Attention. */
    val attentionCount: Int
        get() = sessions.count { it.demandsAttention }

    fun selection(): Session? = sessions.firstOrNull { it.id == selectionId }

    /**
     * Dashboard order: Sessions grouped by Project, each parent followed by its
     * Subagents. Parents come in stored order; Subagents nest under them.
     */
    fun dashboardSessions(): List<Session> {
        val byParent = sessions.groupBy { it.parentId }
        val ordered = mutableListOf<Session>()
        sessions.filter { it.parentId == null }.forEach { parent ->
            ordered += parent
            ordered += byParent[parent.id].orEmpty()
        }
        // A Subagent whose parent is not on the list still deserves a row.
        val shown = ordered.map { it.id }.toSet()
        ordered += sessions.filter { it.parentId != null && it.id !in shown }
        return ordered
    }

    fun select(id: String) {
        if (sessions.any { it.id == id }) selectionId = id
    }

    fun moveSelection(offset: Int) {
        val rows = dashboardSessions()
        val index = rows.indexOfFirst { it.id == selectionId }
        val next = (index + offset).coerceIn(rows.indices)
        if (index == -1) return
        selectionId = rows[next].id
    }

    /** Jump the Selection to the next Session demanding Attention, if any. */
    fun nextAttention() {
        val withAttention = dashboardSessions().filter { it.demandsAttention }
        if (withAttention.isEmpty()) return
        val current = withAttention.indexOfFirst { it.id == selectionId }
        selectionId = withAttention[(current + 1).mod(withAttention.size)].id
    }

    fun openFocus() {
        val id = selectionId ?: return
        screen = Screen.Focus
        loadTranscript(id)
    }

    /** Back from Focus Mode. The Selection is untouched. */
    fun back() {
        screen = Screen.Dashboard
    }

    fun allowApproval() = answerApproval(approve = true)

    fun denyApproval() = answerApproval(approve = false)

    fun sendPrompt() {
        val id = selectionId ?: return
        scope.launch {
            gateway.sendPrompt(id, "carry on")
            loadTranscript(id)
        }
    }

    fun interrupt() {
        val id = selectionId ?: return
        scope.launch { gateway.interruptSession(id) }
    }

    private fun answerApproval(approve: Boolean) {
        val session = selection() ?: return
        val approvalId = session.approvalId ?: return
        scope.launch {
            gateway.answerApproval(session.id, approvalId, approve)
            loadTranscript(session.id)
        }
    }

    private fun loadTranscript(sessionId: String) {
        scope.launch { transcripts = transcripts + (sessionId to gateway.getTranscript(sessionId)) }
    }

    private fun onSessionChanged(changed: Session) {
        sessions = sessions.map { if (it.id == changed.id) changed else it }
    }
}

/** True when the Selection can be interrupted: only Working work can be stopped. */
fun Session.canInterrupt(): Boolean = status == SessionStatus.Working

/** True when the Selection has an Approval waiting on the user. */
fun Session.isWaitingOnApproval(): Boolean = status == SessionStatus.Waiting && approvalId != null
