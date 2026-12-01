package io.github.hazm8.heimdall.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.core.dashboardOrder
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

    /** Sessions that stopped on a failure: the ones the top bar calls out first. */
    val errorCount: Int
        get() = sessions.count { it.status == SessionStatus.Error }

    fun selection(): Session? = sessions.firstOrNull { it.id == selectionId }

    /**
     * Dashboard order: grouped by Project, each parent followed by its Subagents.
     * See [dashboardOrder] in :core for the rule (and the header-contiguity trap).
     */
    fun dashboardSessions(): List<Session> = sessions.dashboardOrder()

    fun select(id: String) {
        if (sessions.any { it.id == id }) selectionId = id
    }

    fun moveSelection(offset: Int) {
        val rows = dashboardSessions()
        val index = rows.indexOfFirst { it.id == selectionId }
        if (index == -1) return
        val next = (index + offset).coerceIn(rows.indices)
        selectionId = rows[next].id
    }

    /**
     * Jump the Selection to the first Session of the next or previous Project, wrapping at
     * the ends. The triggers do this: one press, one Project.
     */
    fun moveProject(offset: Int) {
        val rows = dashboardSessions()
        val index = rows.indexOfFirst { it.id == selectionId }
        if (index == -1) return
        val starts = rows.indices.filter { it == 0 || rows[it - 1].project != rows[it].project }
        val next =
            if (offset > 0) {
                starts.firstOrNull { it > index } ?: starts.first()
            } else {
                starts.lastOrNull { it < index } ?: starts.last()
            }
        selectionId = rows[next].id
    }

    /**
     * The right stick's scroll through the Dashboard, in pixels per frame. The Activity
     * sets it while the stick is tilted; the Dashboard drains it. Zero means centred.
     */
    var scrollVelocity by mutableStateOf(0f)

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
