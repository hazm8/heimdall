package io.github.hazm8.heimdall.ui

import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.core.dashboardOrder
import io.github.hazm8.heimdall.link.ConnectionState
import io.github.hazm8.heimdall.link.HermesGateway
import io.github.hazm8.heimdall.link.TranscriptResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * All UI state for both screens, driven by one [HermesGateway] — the Fake with mock
 * Sessions, or Bifrost against the PC.
 *
 * The Selection is our own state (no Compose focus), moved by the D-pad and touch;
 * Focus Mode is a full replacement of the Dashboard on the top screen and the
 * Selection survives the round trip. The Action Deck reads and acts on the same
 * state, so the two screens always agree.
 */
class HeimdallAppState(
    private val gateway: HermesGateway,
    private val scope: CoroutineScope,
    /** The device name Bifrost paired this Thor under, shown in the top bar. */
    val deviceName: String = "",
    /** What that device may do ("operator"), also shown in the top bar. */
    val role: String = "",
    /**
     * Called once when Bifrost refuses this Device for good: the app returns to Setup.
     * Revocation is not a disconnect to ride out, so it is not a link state.
     */
    private val onRevoked: () -> Unit = {},
) {
    var sessions by mutableStateOf<List<Session>>(emptyList())
        private set
    var transcripts by mutableStateOf<Map<String, List<AgentMessage>>>(emptyMap())
        private set

    /**
     * Why the last Transcript read failed, per Session, until a later read succeeds.
     *
     * A failed read is not an empty Transcript: the rows keep whatever they had, and
     * Focus Mode shows this reason rather than claiming the Session has nothing to say
     * (issue #58).
     */
    var transcriptFailures by mutableStateOf<Map<String, String>>(emptyMap())
        private set

    /** The one Session the Action Deck acts on. See GLOSSARY.md:Selection. */
    var selectionId by mutableStateOf<String?>(null)
        private set

    /** Which of the two top-screen views is showing. See GLOSSARY.md:Focus Mode. */
    var screen by mutableStateOf(Screen.Dashboard)
        private set

    /**
     * What the link to Bifrost is doing, mirrored from [HermesGateway.connection].
     * The screens read this and nothing else: they never guess from a failed call
     * whether the socket is alive.
     */
    var connection by mutableStateOf<ConnectionState>(ConnectionState.Connecting)
        private set

    /** True only while the socket is up: while it is down, a call is refused, not queued. */
    val connected: Boolean
        get() = connection is ConnectionState.Connected

    /** What the top screen shows, ready to branch on. */
    val topScreenMode: TopScreenMode
        get() =
            when (connection) {
                ConnectionState.Connecting -> TopScreenMode.Connecting
                ConnectionState.Connected -> TopScreenMode.Live
                is ConnectionState.Reconnecting -> TopScreenMode.Reconnecting
                is ConnectionState.NotConnected -> TopScreenMode.NotConnected
            }

    /** What the top screen says about a link that is not up, in the user's words. */
    val linkProblem: String?
        get() =
            when (val link = connection) {
                is ConnectionState.Reconnecting -> "Reconnecting to Bifrost… try ${link.attempt}"
                is ConnectionState.NotConnected ->
                    when (val reason = link.reason) {
                        is ConnectionState.NotConnected.Reason.Unreachable -> reason.detail
                        ConnectionState.NotConnected.Reason.Revoked -> REVOKED_NOTICE
                    }
                else -> null
            }

    /**
     * The last call the PC refused, per Session, until that Session's next success.
     * The top screen shows it beside the Session: a refused Prompt or Approval must
     * never look like a dead button. See GLOSSARY.md:Refusal.
     */
    var refusals by mutableStateOf<Map<String, Refusal>>(emptyMap())
        private set

    private var subscribed = false

    /** One movement of the Selection, wherever it comes from. */
    private fun changeSelection(id: String) {
        selectionId = id
        schedulePrefetch(id)
    }

    private var prefetchJob: Job? = null

    /**
     * Prefetch the Selection's Transcript once it has rested: flicking through rows must
     * not fire a session.history per row, so each movement restarts one debounced wait.
     * Cached Sessions are left alone — the fetch only buys a fast Focus Mode open.
     */
    private fun schedulePrefetch(sessionId: String) {
        prefetchJob?.cancel()
        prefetchJob =
            scope.launch {
                delay(PREFETCH_DEBOUNCE_MS)
                if (transcripts[sessionId] == null) loadTranscript(sessionId)
            }
    }

    /** The collector that mirrors the link; cancelled once a revoked Device leaves for Setup. */
    private var linkJob: Job? = null

    init {
        linkJob = scope.launch { gateway.connection.collect { next -> onConnection(next) } }
        load()
    }

    /**
     * Follow the link, which owns the socket and therefore the truth.
     *
     * Revocation leaves for Setup: it cannot be retried. A reconnect re-lists — the
     * cache is stale by exactly the outage — and re-reads the Transcript that is on
     * screen, while keeping everything else the user was looking at.
     */
    private fun onConnection(next: ConnectionState) {
        val previous = connection
        connection = next
        if (next is ConnectionState.NotConnected && next.reason == ConnectionState.NotConnected.Reason.Revoked) {
            linkJob?.cancel()
            onRevoked()
            return
        }
        if (next !is ConnectionState.Connected || previous is ConnectionState.Connected) return
        load()
        if (screen == Screen.Focus) selectionId?.let { loadTranscript(it) }
    }

    /** The one re-list loop, kept so a second call cannot start a second clock. */
    private var following: Job? = null

    /**
     * Re-list on a short clock.
     *
     * Hermes announces an Approval only to a Device already attached to that Session, and
     * its `sessions.changed` signal carries no status, so a Session that starts waiting on
     * the PC reaches the Dashboard on the next listing and no sooner. Two seconds is the
     * "within a couple of seconds" the Delivery is judged by.
     */
    fun followChanges() {
        if (following != null) return
        following =
            scope.launch {
                while (true) {
                    delay(REFRESH_INTERVAL_MS)
                    if (connected) load()
                }
            }
    }

    private var loading = false

    /**
     * List once. A successful listing replaces the cache — on a reconnect that is what
     * drops finished Sessions and brings the new ones in — and keeps the Selection
     * where it was unless its Session is gone. A failed listing changes nothing: the
     * link state says what happened, and stale Sessions stay readable while it is down.
     */
    private fun load() {
        if (loading) return
        loading = true
        scope.launch {
            runCatching { gateway.listStoredSessions() }
                .onSuccess { listed ->
                    sessions = listed
                    if (selectionId == null || listed.none { it.id == selectionId }) {
                        selectionId = listed.firstOrNull()?.id
                    }
                    if (!subscribed) {
                        subscribed = true
                        gateway.subscribeToChanges { changed -> onSessionChanged(changed) }
                    }
                }
            loading = false
        }
    }

    /**
     * The user's "Try now": dial at once, resetting the backoff. The link reports what
     * happens; nothing else changes, and nothing is queued.
     */
    fun tryNow() = gateway.tryNow()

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
        if (sessions.any { it.id == id }) changeSelection(id)
    }

    fun moveSelection(offset: Int) {
        val rows = dashboardSessions()
        val index = rows.indexOfFirst { it.id == selectionId }
        if (index == -1) return
        val next = (index + offset).coerceIn(rows.indices)
        changeSelection(rows[next].id)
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
        schedulePrefetch(rows[next].id)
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
        changeSelection(withAttention[(current + 1).mod(withAttention.size)].id)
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

    /** Answer the Selection's pending Approval, once. See GLOSSARY.md:Approval. */
    fun answerApproval(approve: Boolean) {
        val session = selection()
        val approval = session?.pendingApproval
        if (session == null || approval == null) return
        val blocked = linkRefusal()
        if (blocked != null) {
            record(session.id, Refusal.Call.Approval, success = false, reason = blocked)
        } else {
            scope.launch {
                val result = gateway.answerApproval(session.id, approval, approve)
                record(session.id, Refusal.Call.Approval, success = result.success, reason = result.error)
                loadTranscript(session.id)
            }
        }
    }

    /**
     * Why a call that needs the link cannot be made right now; null while it is up.
     * Nothing is queued for later: a Prompt sent minutes late into a Session that has
     * moved on is worse than an obvious refusal (issue #37, answer 4).
     */
    private fun linkRefusal(): String? =
        when (connection) {
            is ConnectionState.Reconnecting -> "Reconnecting — press again when the link is back"
            is ConnectionState.NotConnected -> linkProblem
            else -> null
        }

    /** True while the Prompt field owns the Deck's focus. See GLOSSARY.md:Composing. */
    var composing by mutableStateOf(false)
        private set

    /** What has been typed on the Deck. Discarded on Cancel; only Send sends it. */
    var draft by mutableStateOf("")

    /**
     * Open Composing on a fresh draft, or close it and throw the draft away.
     * See GLOSSARY.md:Composing.
     */
    fun compose(open: Boolean) {
        if (open && (selectionId == null || !connected)) return
        composing = open
        draft = ""
    }

    /** Send the draft. Nothing is sent until this, and an empty draft sends nothing. */
    fun sendPrompt() {
        val id = selectionId
        val prompt = draft.trim()
        if (id == null || prompt.isEmpty()) return
        val blocked = linkRefusal()
        if (blocked != null) {
            record(id, Refusal.Call.Prompt, success = false, reason = blocked)
        } else {
            composing = false
            draft = ""
            scope.launch {
                val result = gateway.sendPrompt(id, prompt)
                record(id, Refusal.Call.Prompt, success = result.success, reason = result.error)
                loadTranscript(id)
            }
        }
    }

    fun interrupt() {
        val id = selectionId ?: return
        linkRefusal()?.let { reason ->
            record(id, Refusal.Call.Interrupt, success = false, reason = reason)
            return
        }
        scope.launch { gateway.interruptSession(id) }
    }

    /**
     * Keep one call's outcome against its Session: a refusal replaces the last one and
     * shows until the next call to that Session succeeds, which clears it.
     */
    private fun record(
        sessionId: String,
        call: Refusal.Call,
        success: Boolean,
        reason: String?,
    ) {
        if (success) {
            if (refusals.containsKey(sessionId)) refusals = refusals - sessionId
            return
        }
        val refusal = Refusal(call, reason?.takeIf { it.isNotBlank() } ?: NO_REASON_GIVEN)
        refusals = refusals + (sessionId to refusal)
        // Greppable on the Thor: the call and the PC's reason only, never Session content.
        Log.w(REFUSAL_TAG, "${call.method} refused: ${refusal.reason}")
    }

    private fun loadTranscript(sessionId: String) {
        scope.launch {
            // The round trip we can't hide: logged so the Focus Mode open cost is greppable
            // on the Thor — the tag finds it, the line says whether rows or a failure came back.
            val startedAt = SystemClock.elapsedRealtime()
            val result = gateway.getTranscript(sessionId)
            val elapsedMs = SystemClock.elapsedRealtime() - startedAt
            // The id is hashed, never the Session name: no content in logs (ADR-0003).
            val timing = transcriptTimingLine(result, elapsedMs)
            if (result is TranscriptResult.Failed) Log.w(TIMING_TAG, timing) else Log.i(TIMING_TAG, timing)
            when (result) {
                is TranscriptResult.Read -> {
                    transcripts = transcripts + (sessionId to result.messages)
                    if (transcriptFailures.containsKey(sessionId)) transcriptFailures -= sessionId
                }
                is TranscriptResult.Failed -> {
                    // Keep any last good rows: stale is honest, an empty Session is not.
                    transcriptFailures = transcriptFailures + (sessionId to result.reason)
                }
            }
        }
    }

    private fun onSessionChanged(changed: Session) {
        sessions = sessions.map { if (it.id == changed.id) changed else it }
    }
}

/**
 * What the top screen shows. A small, testable map from the link's story to the one
 * screen the user is looking at: the Connecting panel, the Reconnecting banner over
 * a dimmed Dashboard or Focus Mode, the Not connected panel, or the live screen.
 */
enum class TopScreenMode {
    Connecting,
    Reconnecting,
    NotConnected,
    Live,
}

/** The one wording for a revoked Device, in the app and on the Setup screen. */
const val REVOKED_NOTICE = "This device was revoked"

/**
 * A call the PC refused, kept against its Session until that Session's next call
 * succeeds. See GLOSSARY.md:Refusal.
 */
data class Refusal(
    /** What the user asked for. */
    val call: Call,
    /** The PC's own reason, verbatim: never a paraphrase, never a friendlier default. */
    val reason: String,
) {
    /** The calls a Refusal can be about, named as the wire names them. */
    enum class Call(
        val method: String,
        val title: String,
    ) {
        Prompt("prompt.submit", "Prompt refused"),
        Approval("approval.respond", "Approval refused"),
        Interrupt("session.interrupt", "Interrupt refused"),
    }
}

/** What the panel says when a failed result carried no reason at all. */
internal const val NO_REASON_GIVEN = "The PC gave no reason."

/** Grep this tag on the Thor for refused calls. */
private const val REFUSAL_TAG = "Heimdall.Gateway"

/** True when the Selection can be interrupted: only Working work can be stopped. */
fun Session.canInterrupt(): Boolean = status == SessionStatus.Working

/** True when the Selection has an Approval waiting on the user. */
fun Session.isWaitingOnApproval(): Boolean = status == SessionStatus.Waiting && pendingApproval != null

/** How long the Selection must rest before its Transcript is prefetched. */
internal const val PREFETCH_DEBOUNCE_MS = 300L

/** How often a connected app re-lists, so a change raised on the PC arrives. */
internal const val REFRESH_INTERVAL_MS = 2_000L

/** Grep this tag on the Thor for the session.history timing lines. */
private const val TIMING_TAG = "Heimdall.FocusTiming"

/**
 * The FocusTiming line for one read.
 *
 * A failed read says so and carries the PC's reason; a successful one says how many
 * rows came back. So `0 rows` always means the Session really has no messages, and a
 * failure is greppable as a failure (issue #58).
 */
internal fun transcriptTimingLine(
    result: TranscriptResult,
    elapsedMs: Long,
): String =
    when (result) {
        is TranscriptResult.Read -> "session.history ${result.messages.size} rows in $elapsedMs ms"
        is TranscriptResult.Failed -> "session.history failed in $elapsedMs ms: ${result.reason}"
    }
