package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.link.protocol.CanonicalPendingPrompt
import io.github.hazm8.heimdall.link.protocol.CanonicalSnapshot
import io.github.hazm8.heimdall.link.protocol.ProjectsTreeResult
import io.github.hazm8.heimdall.link.protocol.PromptResponseResult
import io.github.hazm8.heimdall.link.protocol.PromptSubmitResult
import io.github.hazm8.heimdall.link.protocol.SessionActiveListResult
import io.github.hazm8.heimdall.link.protocol.SessionHistoryResult
import io.github.hazm8.heimdall.link.protocol.SessionListResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.UUID
import java.util.concurrent.CompletableFuture
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit
import java.util.concurrent.TimeoutException
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicLong

/** A call Bifrost or Hermes refused, or that never came back. Callers turn these into values. */
internal class GatewayFailure(
    message: String,
    cause: Throwable? = null,
) : Exception(message, cause)

/**
 * The real [HermesGateway]: newline-delimited JSON-RPC over the WebSocket Bifrost serves.
 *
 * Bifrost admits the Device by the token in the upgrade's `Authorization` header and
 * refuses any method outside its Role (ADR-0003). That token is the only credential
 * here, it lives no longer than this connection, and nothing on the path is logged —
 * neither the token nor Session content.
 *
 * Sessions come from `session.list`, their status from `session.active_list`, and the
 * Project each one belongs to from `projects.tree` (read at most once every
 * [PROJECTS_TTL_MS]), so the Dashboard can group them. This connection's own calls win
 * over all of them for as long as it lives, so the Dashboard sees the effect of a resume,
 * an interrupt or an Approval as soon as the call returns.
 *
 * An Approval is the one thing Hermes does not put in either listing. The session
 * authority announces it with an `approval.request` *event*, carries a prompt already
 * waiting in the `session.resume` snapshot's `prompts`, and ends it with
 * `approval.settled`. It names the prompt by `prompt_id` *within* an
 * `execution_generation`, and `approval.respond` answers exactly that pair — a stale
 * generation is refused. So this connection joins every live Session as soon as it is
 * listed ([joinLive]), which is also how the snapshot's pending prompt reaches the Deck.
 * Hermes withholds server→client requests from a client that never advertised it answers
 * them, so [advertise] still runs before any other call.
 *
 * The socket is replaceable. OkHttp's `onFailure` and `onClosed`, a `send()` that returns
 * false, an unanswered 30 s ping and a call that never comes back all mean the socket is
 * not carrying traffic; the connection then discards it — never reuses it — and dials
 * again with the same stored endpoint and token. [ReconnectBackoff] spaces the attempts,
 * and [connection] tells the screens what is happening. A revoked Device is refused at
 * the upgrade (401) or closed with a revocation reason; that is not retried, and
 * [ConnectionState.NotConnected.Reason.Revoked] sends the app back to Setup.
 *
 * shortcut: `sessions.changed` is a bare "refetch the list" signal with no status in it,
 * so this adapter ignores it and the app re-lists on a clock instead.
 */
class BifrostConnection private constructor(
    private val endpoint: String,
    private val deviceToken: String,
    private val backoff: ReconnectBackoff,
    private val scope: CoroutineScope,
    httpClient: OkHttpClient,
    /** How long one call waits for its reply before the socket is judged silent. */
    private val rpcTimeoutMillis: Long = RPC_TIMEOUT_MILLIS,
) : HermesGateway {
    /** The two stored values are all a dial needs: no new credential, no new pairing. */
    constructor(endpoint: String, deviceToken: String) : this(
        endpoint,
        deviceToken,
        ReconnectBackoff(),
        CoroutineScope(SupervisorJob() + Dispatchers.IO),
        defaultClient(),
    )

    /** A connection whose waits and threads a test controls; never used by the app. */
    internal constructor(
        endpoint: String,
        deviceToken: String,
        backoff: ReconnectBackoff,
        scope: CoroutineScope,
        rpcTimeoutMillis: Long = RPC_TIMEOUT_MILLIS,
    ) : this(endpoint, deviceToken, backoff, scope, defaultClient(), rpcTimeoutMillis)

    /**
     * Bifrost mints an upstream ticket before it upgrades this socket, and minting
     * starts the Hermes CLI, which costs about five seconds. The handshake therefore
     * takes longer than OkHttp's ten-second default read timeout, and the device
     * would give up just before the socket came up. Give the handshake room; the
     * timeout that matters once it is up is the per-call one below.
     */
    private val client = httpClient

    private val _connection = MutableStateFlow<ConnectionState>(ConnectionState.Connecting)

    override val connection: StateFlow<ConnectionState> = _connection.asStateFlow()

    private val pending = ConcurrentHashMap<Long, CompletableFuture<JsonElement>>()
    private val nextId = AtomicLong(1)
    private val statuses = ConcurrentHashMap<String, SessionStatus>()
    private val sessions = ConcurrentHashMap<String, Session>()
    private val listeners = CopyOnWriteArrayList<(Session) -> Unit>()

    /** The Approval Hermes is waiting on each Session for, by Session id. */
    private val approvals = ConcurrentHashMap<String, PendingApproval>()

    /** False until this Device has said it answers server→client requests. See [advertise]. */
    private val advertised = AtomicBoolean(false)

    /** Live Sessions this socket has already joined, so an Approval on one can reach us. */
    private val attached = ConcurrentHashMap.newKeySet<String>()

    /** The Project grouping, and when it was read; see [projectOfSession]. */
    @Volatile private var projectsBySession: Map<String, String> = emptyMap()

    @Volatile private var projectsReadAt = 0L

    /** Guards [socket] and [dialCycle]: two threads must never dial or replace twice. */
    private val lock = Any()

    /**
     * The socket calls go into, non-null only while it is believed open. A dead socket
     * is discarded here, so no call can ever be sent into one that is gone.
     */
    @Volatile
    private var socket: WebSocket? = null

    /** The dial cycle callers wait on while there is no socket; null between cycles. */
    private var dialCycle: CompletableFuture<WebSocket>? = null

    /** True once a socket has been up: a later failure reconnects; the first one does not. */
    @Volatile
    private var everConnected = false

    override suspend fun listStoredSessions(): List<Session> =
        withContext(Dispatchers.IO) {
            val stored = decode<SessionListResult>(call(GatewayMethod.SessionList)).sessions
            val active = decode<SessionActiveListResult>(call(GatewayMethod.SessionActiveList)).sessions
            val projectOf = projectOfSession()
            val byId = active.associateBy { it.id }
            joinLive(active.map { it.id })
            stored.map { row ->
                row
                    .toSession(byId[row.id], statuses[row.id], approvals[row.id], projectOf[row.id])
                    .also { sessions[it.id] = it }
            }
        }

    /**
     * Session id -> Project label, from `projects.tree`'s own grouping, re-read at most once
     * every [PROJECTS_TTL_MS].
     *
     * One call, because the tree answers "which Sessions belong to which Project" in one
     * round trip and is the only method that does: `projects.list` has no membership and
     * `projects.project_sessions` would cost one heavy call per Project. It is also the one
     * call here that reads the whole Sessions table and probes git roots, and the Dashboard
     * re-lists every two seconds, so it is cached: Projects change when the user edits one,
     * not when a Session ticks. A Session created inside the window shows as No Project
     * until the next read, which is the cost of not asking 30 times a minute.
     *
     * A refused or timed-out tree is not a failed listing: the last grouping is kept (or
     * none), and the read is not retried until the window ends, so a slow tree cannot turn
     * every listing into a timeout.
     */
    private suspend fun projectOfSession(): Map<String, String> {
        val now = System.currentTimeMillis()
        val cached = projectsBySession
        if (now - projectsReadAt < PROJECTS_TTL_MS) return cached
        return try {
            decode<ProjectsTreeResult>(call(GatewayMethod.ProjectsTree))
                .projects
                .filterNot { it.isNoProject }
                .flatMap { project -> project.sessionIds.orEmpty().map { it to project.label } }
                .toMap()
                .also { projectsBySession = it }
        } catch (_: GatewayFailure) {
            cached
        }.also { projectsReadAt = now }
    }

    override suspend fun listLiveSessions(): List<Session> = listStoredSessions().filter { it.status.isLive }

    override suspend fun resumeSession(sessionId: String): Session =
        withContext(Dispatchers.IO) {
            val snapshot =
                try {
                    attach(sessionId)
                } catch (failure: GatewayFailure) {
                    // Hermes's own reason, not a guess: saying "unknown" for, say, a Session
                    // already live would invent a cause (see GLOSSARY.md:Refusal).
                    throw IllegalArgumentException(failure.message, failure)
                }
            // A fresh snapshot is authoritative for what is waiting: remember it here as
            // [joinLive] does, or the next listing would rebuild the row without it. One
            // that settled while this Device was away must be forgotten, not shown stale.
            // No snapshot means this socket was already joined, so the events it has been
            // receiving keep [approvals] current.
            if (snapshot != null) {
                snapshot.pendingApproval()?.let { approvals[sessionId] = it } ?: forgetApproval(sessionId)
            }
            val approval = approvals[sessionId]
            // A prompt already waiting makes the Session Waiting, not Working: the turn is
            // parked on the user and the Deck must offer the answer.
            val status = if (approval != null) SessionStatus.Waiting else SessionStatus.Working
            val known = sessions[sessionId]
            record(
                Session(
                    id = sessionId,
                    title = known?.title ?: sessionId,
                    status = status,
                    preview = known?.preview,
                    lastActiveAt = known?.lastActiveAt,
                    pendingApproval = approval,
                    project = known?.project,
                    profile = known?.profile ?: "default",
                    demandsAttention = status.demandsAttention,
                ),
            )
        }

    override suspend fun getTranscript(sessionId: String): TranscriptResult =
        withContext(Dispatchers.IO) {
            val history =
                try {
                    decode<SessionHistoryResult>(
                        call(GatewayMethod.SessionHistory, stringParams("session_id" to sessionId)),
                    )
                } catch (failure: GatewayFailure) {
                    // The read did not happen. An empty list here would claim the Session
                    // has no messages, which is the bug in issue #58.
                    return@withContext TranscriptResult.Failed(failure.message ?: NOT_CONNECTED_REASON)
                }
            TranscriptResult.Read(history.messages.mapIndexed { index, row -> row.toAgentMessage(index) })
        }

    override suspend fun sendPrompt(
        sessionId: String,
        prompt: String,
    ): PromptResult =
        withContext(Dispatchers.IO) {
            val params =
                buildJsonObject {
                    put("session_id", JsonPrimitive(sessionId))
                    put("text", JsonPrimitive(prompt))
                    // The gateway refuses a submit with no request identity (invalid_params),
                    // even though its published contract does not list one.
                    put("submission_id", JsonPrimitive(UUID.randomUUID().toString()))
                }
            try {
                // A submit is refused (permission_denied) from a connection that has not
                // attached to the Session, so join it if this socket has not already. That
                // is the whole effect wanted here, not the snapshot.
                attach(sessionId)
                val result = decode<PromptSubmitResult>(call(GatewayMethod.PromptSubmit, params))
                PromptResult(success = true, messageId = result.userRowId?.let { "row-$it" } ?: result.admissionId)
            } catch (failure: GatewayFailure) {
                PromptResult(success = false, error = failure.message)
            }
        }

    override suspend fun interruptSession(sessionId: String) {
        withContext(Dispatchers.IO) {
            try {
                call(GatewayMethod.SessionInterrupt, stringParams("session_id" to sessionId))
            } catch (_: GatewayFailure) {
                // An unknown Session has nothing to stop, which the interface calls success.
            }
            sessions[sessionId]?.let { record(it.withStatus(SessionStatus.Idle)) }
        }
    }

    override suspend fun answerApproval(
        sessionId: String,
        approval: PendingApproval,
        approve: Boolean,
    ): ApprovalResult =
        withContext(Dispatchers.IO) {
            val params =
                buildJsonObject {
                    put("session_id", JsonPrimitive(sessionId))
                    // Exactly the authority's key set: `execution_generation` and
                    // `prompt_id` name the prompt; `choice` is one it offered.
                    put("execution_generation", JsonPrimitive(approval.executionGeneration))
                    put("prompt_id", JsonPrimitive(approval.promptId))
                    put("choice", JsonPrimitive(if (approve) APPROVE_ONCE else DENY))
                }
            try {
                val result = decode<PromptResponseResult>(call(GatewayMethod.ApprovalRespond, params))
                if (result.status != RESOLVED) {
                    // `already_resolved`: the authority had nothing pending under that
                    // generation, so the Deck's answer changed nothing.
                    return@withContext ApprovalResult(
                        success = false,
                        error = "No pending Approval: ${approval.promptId}",
                    )
                }
                val decided = if (approve) SessionStatus.Working else SessionStatus.Idle
                forgetApproval(sessionId)
                sessions[sessionId]?.let { record(it.withStatus(decided).copy(pendingApproval = null)) }
                ApprovalResult(success = true, approvalId = approval.promptId)
            } catch (failure: GatewayFailure) {
                ApprovalResult(success = false, error = failure.message)
            }
        }

    override suspend fun subscribeToChanges(onChange: (Session) -> Unit): () -> Unit {
        listeners += onChange
        return { listeners -= onChange }
    }

    override fun tryNow() {
        synchronized(lock) {
            if (socket != null || dialCycle != null) return
            val cycle = CompletableFuture<WebSocket>()
            dialCycle = cycle
            scope.launch { runDialCycle(cycle, immediate = true) }
        }
    }

    /**
     * Say once, before any other call, that this Device answers server→client requests.
     *
     * Hermes withholds those requests (clarify, sudo, secret) from a client that never
     * advertised it answers them, so a failure here must stop the caller rather than be
     * swallowed. An Approval is not one of those requests: the session authority announces
     * it as an `approval.request` event (see the class doc), so advertising does not raise
     * one and an Approval is never withdrawn for want of it.
     */
    private suspend fun advertise() {
        if (!advertised.compareAndSet(false, true)) return
        try {
            call(
                GatewayMethod.ClientCapabilities,
                buildJsonObject { put("server_requests", JsonPrimitive(true)) },
            )
        } catch (failure: GatewayFailure) {
            advertised.set(false)
            throw failure
        }
    }

    /**
     * The socket to send on, dialling (or joining the dial in flight) when there is none.
     *
     * While the link is down this waits for the attempt in flight and fails honestly if
     * that attempt fails last; it never sends into the discarded socket. A link that was
     * never up does not retry on a call: Try now is the user's decision, not a call's.
     */
    private fun openSocket(): WebSocket {
        requireDialable()
        return awaitDial(cycleToJoin())
    }

    /** Fail fast when the link is down for good, with the reason the screen is showing. */
    private fun requireDialable() {
        val current = _connection.value
        if (current is ConnectionState.NotConnected) throw GatewayFailure(reasonText(current.reason))
    }

    /** The dial cycle to wait on: the one in flight, or a new one for this call's dial. */
    private fun cycleToJoin(): CompletableFuture<WebSocket> =
        synchronized(lock) {
            socket?.let { live -> return CompletableFuture.completedFuture(live) }
            dialCycle ?: CompletableFuture<WebSocket>().also { fresh ->
                dialCycle = fresh
                scope.launch { runDialCycle(fresh, immediate = !everConnected) }
            }
        }

    /** Wait for the dial cycle; a cycle that ends without a socket is a failure here. */
    private fun awaitDial(cycle: CompletableFuture<WebSocket>): WebSocket =
        runCatching { cycle.get(LINK_WAIT_SECONDS, TimeUnit.SECONDS) }
            .getOrElse { failure -> throw waitingFailure(failure) }

    /** What a completed-with-failure dial cycle means to the caller. */
    private fun waitingFailure(failure: Throwable): GatewayFailure =
        when (failure) {
            is TimeoutException -> GatewayFailure("Bifrost did not come back in time", failure)
            is InterruptedException -> {
                Thread.currentThread().interrupt()
                GatewayFailure("Interrupted while waiting for Bifrost", failure)
            }
            is ExecutionException -> GatewayFailure(failure.cause?.message ?: NOT_CONNECTED_REASON, failure.cause)
            else -> GatewayFailure("Bifrost is not connected", failure)
        }

    /**
     * One dial cycle: dial until a socket opens, then hand it to everyone waiting.
     *
     * A never-connected link stops at the first failure with [ConnectionState.NotConnected]
     * and waits for [tryNow]; a link that was up keeps climbing [ReconnectBackoff], because
     * a Bifrost that restarts must heal without the user. The wait sits after a failed
     * attempt, so the time an attempt itself spent is not added to it.
     */
    private suspend fun runDialCycle(
        cycle: CompletableFuture<WebSocket>,
        immediate: Boolean,
    ) {
        var attempt = 0
        var waits = 0
        try {
            while (true) {
                attempt += 1
                announceDial(attempt)
                if (attempt > 1 || !immediate) delay(backoff.delayMillis(++waits))
                when (val outcome = dialAttempt(cycle)) {
                    is DialAttempt.Opened -> {
                        install(cycle, outcome.socket)
                        return
                    }
                    DialAttempt.Retry -> Unit
                    DialAttempt.Stop -> return
                }
            }
        } finally {
            synchronized(lock) { if (dialCycle === cycle) dialCycle = null }
        }
    }

    /** What one dial produced: a socket, another try, or a link that is down for good. */
    private sealed interface DialAttempt {
        data class Opened(
            val socket: WebSocket,
        ) : DialAttempt

        data object Retry : DialAttempt

        data object Stop : DialAttempt
    }

    /** One dial, with its two terminal cases taken care of here. */
    private fun dialAttempt(cycle: CompletableFuture<WebSocket>): DialAttempt =
        try {
            DialAttempt.Opened(dialOnce())
        } catch (_: DeviceRevoked) {
            refuseRevoked(cycle)
            DialAttempt.Stop
        } catch (failure: GatewayFailure) {
            if (everConnected) {
                DialAttempt.Retry
            } else {
                refuseFirstDial(cycle, failure)
                DialAttempt.Stop
            }
        }

    /** Say what the next attempt is, before it is made. */
    private fun announceDial(attempt: Int) {
        _connection.value =
            if (everConnected) {
                ConnectionState.Reconnecting(attempt)
            } else {
                ConnectionState.Connecting
            }
    }

    /** A refused Device: the link is down for good, and every waiter fails with that. */
    private fun refuseRevoked(cycle: CompletableFuture<WebSocket>) {
        _connection.value = ConnectionState.NotConnected(ConnectionState.NotConnected.Reason.Revoked)
        cycle.completeExceptionally(GatewayFailure(REVOKED_REASON))
    }

    /** A link that never came up: say why and stop; only [tryNow] dials again. */
    private fun refuseFirstDial(
        cycle: CompletableFuture<WebSocket>,
        failure: GatewayFailure,
    ) {
        val detail = failure.message ?: NOT_CONNECTED_REASON
        _connection.value = ConnectionState.NotConnected(ConnectionState.NotConnected.Reason.Unreachable(detail))
        cycle.completeExceptionally(GatewayFailure(detail, failure))
    }

    /** Take the fresh socket as the live one, and make it a genuinely new connection. */
    private fun install(
        cycle: CompletableFuture<WebSocket>,
        fresh: WebSocket,
    ) {
        synchronized(lock) {
            socket = fresh
            dialCycle = null
        }
        // A new socket is a new connection: what the old one advertised, which
        // Sessions it joined and what its calls decided are all forgotten.
        advertised.set(false)
        attached.clear()
        statuses.clear()
        approvals.clear()
        everConnected = true
        _connection.value = ConnectionState.Connected
        cycle.complete(fresh)
    }

    /** Open one socket and wait for its handshake; the caller owns what happens next. */
    private fun dialOnce(): WebSocket {
        val opened = CompletableFuture<WebSocket>()
        val request =
            Request
                .Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $deviceToken")
                .build()
        val started =
            try {
                client.newWebSocket(request, Frames(opened))
            } catch (failure: IllegalArgumentException) {
                throw GatewayFailure("Bifrost's address is not usable: ${failure.message}", failure)
            }
        return runCatching { opened.get(DIAL_TIMEOUT_SECONDS, TimeUnit.SECONDS) }
            .getOrElse { failure ->
                started.cancel()
                throw dialFailure(failure)
            }
    }

    /** What a completed-with-failure handshake means. */
    private fun dialFailure(failure: Throwable): Throwable =
        when (failure) {
            is TimeoutException -> GatewayFailure("Bifrost did not answer in time", failure)
            is InterruptedException -> {
                Thread.currentThread().interrupt()
                GatewayFailure("Interrupted while dialling Bifrost", failure)
            }
            is ExecutionException -> failure.cause ?: GatewayFailure("Bifrost refused the connection", failure)
            else -> GatewayFailure("Bifrost refused the connection", failure)
        }

    /**
     * The current socket is gone: fail everything waiting on it and dial again.
     *
     * A late report from a socket that was already discarded is ignored, so an old
     * socket's callback can never take down the one that replaced it.
     */
    private fun socketLost(
        webSocket: WebSocket,
        detail: String,
        revoked: Boolean,
    ) {
        val current =
            synchronized(lock) {
                if (socket !== webSocket) {
                    false
                } else {
                    socket = null
                    true
                }
            }
        if (!current) return
        failPending(GatewayFailure(detail))
        if (revoked) {
            revoke()
        } else {
            startDialCycle()
        }
    }

    /** A dead socket was found outside a callback: discard it and reconnect after a wait. */
    private fun startDialCycle() {
        synchronized(lock) {
            if (socket != null || dialCycle != null || _connection.value is ConnectionState.NotConnected) return
            val cycle = CompletableFuture<WebSocket>()
            dialCycle = cycle
            scope.launch { runDialCycle(cycle, immediate = false) }
        }
    }

    /** Bifrost refused this Device. Nothing here can fix that, so nothing is retried. */
    private fun revoke() {
        val dead = synchronized(lock) { socket.also { socket = null } }
        dead?.cancel()
        failPending(GatewayFailure(REVOKED_REASON))
        _connection.value = ConnectionState.NotConnected(ConnectionState.NotConnected.Reason.Revoked)
    }

    private fun failPending(failure: GatewayFailure) {
        pending.values.forEach { it.completeExceptionally(failure) }
        pending.clear()
    }

    /**
     * One JSON-RPC call against the device socket; returns its `result`.
     *
     * A `send()` that returns false means the frame went nowhere: the socket is treated
     * as dead, the call joins the replacing dial once, and only then fails.
     */
    private suspend fun call(
        method: GatewayMethod,
        params: JsonObject = JsonObject(emptyMap()),
    ): JsonElement {
        if (method != GatewayMethod.ClientCapabilities) advertise()
        val id = nextId.getAndIncrement()
        val frame =
            buildJsonObject {
                put("jsonrpc", JsonPrimitive("2.0"))
                put("id", JsonPrimitive(id))
                put("method", JsonPrimitive(method.wire))
                put("params", params)
            }.toString()
        var sends = 0
        while (true) {
            val target = openSocket()
            val reply = CompletableFuture<JsonElement>()
            pending[id] = reply
            if (target.send(frame)) {
                return awaitReply(id, reply, target, method)
            }
            pending.remove(id)
            socketLost(target, "Bifrost closed the socket", revoked = false)
            sends += 1
            if (sends >= SEND_ATTEMPTS) throw GatewayFailure("Bifrost is not connected")
        }
    }

    /**
     * Wait for one call's reply, then stop tracking it whatever happened.
     *
     * A reply that never comes condemns the socket. The socket is then discarded and
     * replaced by the dial loop, so the next call — the Dashboard's own re-list, or the
     * user's Try now — is carried by a new upstream connection instead of inheriting the
     * silence. Leaving a silent socket in place is what stranded a cold Thor on "Not
     * connected" with a Retry that reused the same socket (#59).
     */
    private fun awaitReply(
        id: Long,
        reply: CompletableFuture<JsonElement>,
        target: WebSocket,
        method: GatewayMethod,
    ): JsonElement {
        try {
            return runCatching { reply.get(rpcTimeoutMillis, TimeUnit.MILLISECONDS) }
                .getOrElse { failure ->
                    if (failure is TimeoutException) {
                        socketLost(target, "Bifrost did not answer ${method.wire}", revoked = false)
                    }
                    throw replyFailure(failure, method)
                }
        } finally {
            pending.remove(id)
        }
    }

    /** What a completed-with-failure call means to its caller. */
    private fun replyFailure(
        failure: Throwable,
        method: GatewayMethod,
    ): GatewayFailure =
        when (failure) {
            is TimeoutException -> GatewayFailure("Bifrost did not answer ${method.wire} in time", failure)
            is ExecutionException ->
                GatewayFailure(failure.cause?.message ?: "Bifrost refused ${method.wire}", failure)
            else -> GatewayFailure("Bifrost refused ${method.wire}", failure)
        }

    /** What the UI says about a link that is not up. One wording, one place. */
    private fun reasonText(reason: ConnectionState.NotConnected.Reason): String =
        when (reason) {
            is ConnectionState.NotConnected.Reason.Unreachable -> reason.detail
            ConnectionState.NotConnected.Reason.Revoked -> REVOKED_REASON
        }

    /**
     * JSON-RPC is peer to peer, so one socket carries this Device's own replies and
     * Hermes's pushes. A reply has an id this Device minted; an event has `method: "event"`
     * and no id. A server→client *request* (`srq-…` id) is the legacy TUI lane asking —
     * the authority announces an Approval as an event instead, so nothing here answers one.
     */
    private fun onFrame(text: String) {
        val frame = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        if ((frame["method"] as? JsonPrimitive) == null) {
            reply(frame["id"] as? JsonPrimitive, frame)
            return
        }
        onEvent(frame["params"] as? JsonObject)
    }

    /** Complete the call waiting on this frame's id. A reply nobody waits for is not ours. */
    private fun reply(
        id: JsonPrimitive?,
        frame: JsonObject,
    ) {
        val waiting = id?.longOrNull?.let(pending::remove) ?: return
        val error = frame["error"] as? JsonObject
        if (error == null) {
            waiting.complete(frame["result"] ?: JsonNull)
        } else {
            waiting.completeExceptionally(GatewayFailure(refusalReason(error)))
        }
    }

    /**
     * What the PC said, in its own words. Bifrost files ADR-0003's refusal under
     * `data.reason`; Hermes puts its reason in `message`. Either is shown as it arrived:
     * a friendlier paraphrase would hide which rule turned the call away.
     */
    private fun refusalReason(error: JsonObject): String {
        val data = error["data"] as? JsonObject
        return data.text("reason") ?: error.text("message") ?: "Hermes refused the call"
    }

    private fun JsonObject?.text(key: String): String? =
        (this?.get(key) as? JsonPrimitive)?.takeIf { it !is JsonNull }?.content?.takeIf { it.isNotBlank() }

    /**
     * Hermes's events. The session authority announces an Approval with `approval.request`
     * (the payload is the prompt) and ends it with `approval.settled` (which names only the
     * prompt); every other event changes nothing this Device shows.
     */
    private fun onEvent(params: JsonObject?) {
        val type = params.text("type")
        val sessionId = params.text("session_id")
        val payload = params?.get("payload") as? JsonObject
        if (type == null || sessionId == null || payload == null) return
        if (type == APPROVAL_REQUEST) {
            onApprovalRequested(sessionId, payload)
        } else if (type == APPROVAL_SETTLED) {
            onApprovalSettled(sessionId, payload.text("prompt_id"))
        }
    }

    /** A prompt is waiting: surface it as the Session's Waiting status and its answer id. */
    private fun onApprovalRequested(
        sessionId: String,
        payload: JsonObject,
    ) {
        // A payload this Device cannot read is dropped rather than crashing the socket
        // thread: an Approval it cannot name is one it could not have answered anyway.
        val prompt =
            runCatching { json.decodeFromString<CanonicalPendingPrompt>(payload.toString()) }.getOrNull()
                ?: return
        // A clarify prompt shares the channel but is not an Approval; v0.1 shows approvals.
        if (prompt.kind != APPROVAL_KIND) return
        val approval = PendingApproval(prompt.promptId, prompt.executionGeneration)
        approvals[sessionId] = approval
        sessions[sessionId]?.let { record(it.withStatus(SessionStatus.Waiting).copy(pendingApproval = approval)) }
    }

    /**
     * A prompt stopped waiting, whoever ended it. Only the prompt this Session is holding
     * is cleared: a later prompt's settle must not hide the one still on screen.
     */
    private fun onApprovalSettled(
        sessionId: String,
        promptId: String?,
    ) {
        if (promptId == null || approvals[sessionId]?.promptId != promptId) return
        forgetApproval(sessionId)
        // The Approval ended on some surface, so the status this connection decided is
        // stale and the Session's turn carries on: let the next listing correct it.
        statuses.remove(sessionId)
        sessions[sessionId]?.let { record(it.withStatus(SessionStatus.Working).copy(pendingApproval = null)) }
    }

    /** Drop this Session's remembered Approval. */
    private fun forgetApproval(sessionId: String) {
        approvals.remove(sessionId)
    }

    /** The Approval a resume snapshot names as already waiting, if any. */
    private fun CanonicalSnapshot.pendingApproval(): PendingApproval? =
        prompts.firstOrNull { it.kind == APPROVAL_KIND }?.let { PendingApproval(it.promptId, it.executionGeneration) }

    /**
     * Join this socket to every live Session, so Hermes can announce an Approval on it.
     *
     * The authority pushes an Approval as an event, so being attached when it is raised is
     * what delivers it; the snapshot also names any prompt already waiting, which is how a
     * Session opened mid-approval shows its answer.
     */
    private suspend fun joinLive(sessionIds: List<String>) {
        for (sessionId in sessionIds) {
            try {
                attach(sessionId)?.pendingApproval()?.let { approvals[sessionId] = it }
            } catch (_: GatewayFailure) {
                // A Session that vanished mid-listing joins on the next one.
            }
        }
    }

    /**
     * Attach this socket to the Session's live feed, unless it already has.
     *
     * Hermes admits `prompt.submit` only from a connection it has attached, so a call that
     * needs the join makes it. A second resume of a Session this socket already joined buys
     * nothing: the feed is the same one. It is also the very call that made a Working
     * Session look unpromptable — `session.resume` is Operator-only, so a redundant attach
     * is what a Viewer's Prompt used to die on (#62, ADR-0003). [attached] is the test, not
     * the Session's status: a Working Session another client holds still has to be joined here.
     *
     * `omit_messages` keeps the join cheap: the Deck pages a Transcript through
     * `session.history` and has no use for the whole of it here.
     */
    private suspend fun attach(sessionId: String): CanonicalSnapshot? {
        if (!attached.add(sessionId)) return null
        return try {
            decode<CanonicalSnapshot>(call(GatewayMethod.SessionResume, resumeParams(sessionId)))
        } catch (failure: GatewayFailure) {
            attached -= sessionId
            throw failure
        }
    }

    /**
     * `session.resume`'s parameters. The join never reads the Transcript — the Deck pages it
     * through `session.history` — so `omit_messages` always saves the whole-lineage read.
     */
    private fun resumeParams(sessionId: String): JsonObject =
        buildJsonObject {
            put("session_id", JsonPrimitive(sessionId))
            put("omit_messages", JsonPrimitive(true))
        }

    private inline fun <reified T> decode(result: JsonElement): T = json.decodeFromString(result.toString())

    /** Remember one of this connection's own transitions, and tell subscribers. */
    private fun record(session: Session): Session {
        statuses[session.id] = session.status
        sessions[session.id] = session
        // Copy first: a listener may unsubscribe while being notified.
        listeners.toList().forEach { it(session) }
        return session
    }

    /**
     * The socket listener: hands every text frame to [onFrame], opens the dial's future
     * on success and reports a dead socket once, whichever way it died.
     *
     * [opened] distinguishes a socket that never came up (a refused or unreachable
     * upgrade) from one that came up and then died.
     */
    private inner class Frames(
        private val opened: CompletableFuture<WebSocket>,
    ) : WebSocketListener() {
        override fun onOpen(
            webSocket: WebSocket,
            response: Response,
        ) {
            opened.complete(webSocket)
        }

        override fun onMessage(
            webSocket: WebSocket,
            text: String,
        ) {
            // A frame from a discarded socket is not news; one from the socket still
            // being dialled is.
            if (socket == null || socket === webSocket) onFrame(text)
        }

        override fun onClosing(
            webSocket: WebSocket,
            code: Int,
            reason: String,
        ) {
            webSocket.close(NORMAL_CLOSURE, null)
        }

        override fun onClosed(
            webSocket: WebSocket,
            code: Int,
            reason: String,
        ) {
            if (!opened.isDone) {
                opened.completeExceptionally(GatewayFailure("Bifrost closed the connection before it opened"))
                return
            }
            val detail =
                if (reason.isBlank()) "Bifrost closed the connection" else "Bifrost closed the connection: $reason"
            socketLost(webSocket, detail, revoked = reason.contains(REVOKED_MARKER, ignoreCase = true))
        }

        override fun onFailure(
            webSocket: WebSocket,
            t: Throwable,
            response: Response?,
        ) {
            val refused = response?.code == HTTP_UNAUTHORIZED
            if (!opened.isDone) {
                opened.completeExceptionally(
                    if (refused) {
                        DeviceRevoked()
                    } else {
                        GatewayFailure("Bifrost did not answer: ${t.message ?: t.javaClass.simpleName}", t)
                    },
                )
                return
            }
            socketLost(webSocket, "Bifrost connection lost", revoked = refused)
        }
    }

    /** A refused upgrade: Bifrost will not admit this Device again, so nothing is retried. */
    private class DeviceRevoked : Exception(REVOKED_REASON)

    private companion object {
        /**
         * A call's reply budget. The upstream answers `session.list` in single-digit
         * milliseconds even on a freshly minted socket (measured over 12 cold dials, see
         * #59), so this ceiling is not there to accommodate a slow answer: it is there so
         * a socket that has stopped carrying replies is noticed and replaced promptly.
         */
        const val RPC_TIMEOUT_MILLIS = 15_000L

        /** The handshake waits for Bifrost to mint an upstream ticket; see [client]. */
        const val WS_READ_TIMEOUT_SECONDS = 30L

        /** How long a call waits for a replacing socket before it fails honestly. */
        const val LINK_WAIT_SECONDS = 30L

        /** The handshake is slower than a cold HTTP call; give it the room Bifrost needs. */
        const val DIAL_TIMEOUT_SECONDS = 60L

        /** OkHttp's ping: an idle, blackholed socket is noticed within this, not never. */
        const val PING_INTERVAL_SECONDS = 30L

        /** One resend after a `send()` that returned false; a second failure is honestly final. */
        const val SEND_ATTEMPTS = 2

        /** OkHttp reports a refused upgrade as this. */
        const val HTTP_UNAUTHORIZED = 401

        /** A WebSocket's normal closure code. */
        const val NORMAL_CLOSURE = 1000

        /** Bifrost's close reason when it has revoked the Device's token. */
        const val REVOKED_MARKER = "revoked"

        /** The one wording the app shows for a revoked Device. */
        const val REVOKED_REASON = "This device was revoked"

        /** What a first dial that never came up says when the failure carried no message. */
        const val NOT_CONNECTED_REASON = "Bifrost did not answer"

        /** The authority's event when an Approval is waiting; its payload is the prompt. */
        const val APPROVAL_REQUEST = "approval.request"

        /** The authority's event when an Approval stops waiting, whoever ended it. */
        const val APPROVAL_SETTLED = "approval.settled"

        /** Only an Approval is shown on the Deck; a clarify prompt shares the channel. */
        const val APPROVAL_KIND = "approval"

        /** v0.1 answers approve-once or deny; these are the authority's words for them. */
        const val APPROVE_ONCE = "once"
        const val DENY = "deny"

        /** `PromptResponseResult.status` when the prompt this Device named was still open. */
        const val RESOLVED = "resolved"

        /** How long one `projects.tree` answer stands; see [projectOfSession]. */
        const val PROJECTS_TTL_MS = 30_000L

        /** Hermes adds fields within a version; the generated models carry what Heimdall reads. */
        val json = Json { ignoreUnknownKeys = true }

        /** The one client the app dials with: the handshake timeout and the 30 s ping. */
        fun defaultClient(): OkHttpClient =
            OkHttpClient
                .Builder()
                .readTimeout(WS_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
                .pingInterval(PING_INTERVAL_SECONDS, TimeUnit.SECONDS)
                .build()
    }
}

private fun stringParams(vararg pairs: Pair<String, String>): JsonObject =
    buildJsonObject {
        pairs.forEach { (key, value) -> put(key, JsonPrimitive(value)) }
    }
