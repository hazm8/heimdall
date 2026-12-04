package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.link.protocol.ApprovalRespondResult
import io.github.hazm8.heimdall.link.protocol.ProjectsTreeResult
import io.github.hazm8.heimdall.link.protocol.PromptSubmitResult
import io.github.hazm8.heimdall.link.protocol.SessionActiveListResult
import io.github.hazm8.heimdall.link.protocol.SessionHistoryResult
import io.github.hazm8.heimdall.link.protocol.SessionListResult
import io.github.hazm8.heimdall.link.protocol.SessionResumeResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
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
 * Project each one belongs to from `projects.tree` — one call per listing, so the Dashboard
 * can group them. This connection's own calls win over all three for as long as it lives,
 * so the Dashboard sees the effect of a resume, an interrupt or an Approval as soon as the
 * call returns.
 *
 * shortcut: server events are ignored, so a Session that changes on the PC appears on
 * the next listing rather than immediately. Upgrade with `session.events.since`.
 */
class BifrostConnection(
    private val endpoint: String,
    private val deviceToken: String,
) : HermesGateway {
    /**
     * Bifrost mints an upstream ticket before it upgrades this socket, and minting
     * starts the Hermes CLI, which costs about five seconds. The handshake therefore
     * takes longer than OkHttp's ten-second default read timeout, and the device
     * would give up just before the socket came up. Give the handshake room; the
     * timeout that matters once it is up is the per-call one below.
     */
    private val client =
        OkHttpClient
            .Builder()
            .readTimeout(WS_READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()

    private val pending = ConcurrentHashMap<Long, CompletableFuture<JsonElement>>()
    private val nextId = AtomicLong(1)
    private val statuses = ConcurrentHashMap<String, SessionStatus>()
    private val sessions = ConcurrentHashMap<String, Session>()
    private val listeners = CopyOnWriteArrayList<(Session) -> Unit>()

    /** Connects on the first call, so constructing a connection never blocks or fails. */
    private val socket: WebSocket by lazy { connect() }

    override suspend fun listStoredSessions(): List<Session> =
        withContext(Dispatchers.IO) {
            val stored = decode<SessionListResult>(call(GatewayMethod.SessionList)).sessions
            val active = decode<SessionActiveListResult>(call(GatewayMethod.SessionActiveList)).sessions
            val projectOf = projectOfSession()
            val byId = active.associateBy { it.id }
            stored.map { row ->
                row.toSession(byId[row.id], statuses[row.id], projectOf[row.id]).also { sessions[it.id] = it }
            }
        }

    /**
     * Session id -> Project label, read from `projects.tree`'s own grouping once per listing.
     *
     * One call, because the tree answers "which Sessions belong to which Project" in one
     * round trip and is the only method that does: `projects.list` has no membership and
     * `projects.project_sessions` would cost one heavy call per Project. Projects change
     * rarely and the Dashboard only lists on start and on retry, so the listing's own
     * cadence is the refresh cadence — no cache to go stale.
     *
     * A refused or timed-out tree is not a failed listing: every Session keeps its null
     * Project, and the Dashboard shows the one "No Project" group it showed before.
     */
    private fun projectOfSession(): Map<String, String> =
        try {
            decode<ProjectsTreeResult>(call(GatewayMethod.ProjectsTree))
                .projects
                .filterNot { it.isNoProject }
                .flatMap { project -> project.sessionIds.orEmpty().map { it to project.label } }
                .toMap()
        } catch (_: GatewayFailure) {
            emptyMap()
        }

    override suspend fun listLiveSessions(): List<Session> = listStoredSessions().filter { it.status.isLive }

    override suspend fun resumeSession(sessionId: String): Session =
        withContext(Dispatchers.IO) {
            val resumed =
                try {
                    decode<SessionResumeResult>(
                        call(GatewayMethod.SessionResume, stringParams("session_id" to sessionId)),
                    )
                } catch (failure: GatewayFailure) {
                    throw IllegalArgumentException("Unknown Session: $sessionId", failure)
                }
            record(resumed.toSession(sessionId, SessionStatus.Working))
        }

    override suspend fun getTranscript(sessionId: String): List<AgentMessage> =
        withContext(Dispatchers.IO) {
            val history =
                try {
                    decode<SessionHistoryResult>(
                        call(GatewayMethod.SessionHistory, stringParams("session_id" to sessionId)),
                    )
                } catch (_: GatewayFailure) {
                    return@withContext emptyList()
                }
            history.messages.mapIndexed { index, row -> row.toAgentMessage(index) }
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
                // attached to the Session; attaching here keeps the side effect to a press.
                resumeSession(sessionId)
                val result = decode<PromptSubmitResult>(call(GatewayMethod.PromptSubmit, params))
                PromptResult(success = true, messageId = result.userRowId?.let { "row-$it" } ?: result.admissionId)
            } catch (failure: GatewayFailure) {
                PromptResult(success = false, error = failure.message)
            } catch (failure: IllegalArgumentException) {
                // resumeSession's unknown-id answer: nothing to prompt.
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
        approvalId: String,
        approve: Boolean,
    ): ApprovalResult =
        withContext(Dispatchers.IO) {
            val params =
                buildJsonObject {
                    put("session_id", JsonPrimitive(sessionId))
                    put("request_id", JsonPrimitive(approvalId))
                    put("choice", JsonPrimitive(if (approve) "approve" else "deny"))
                }
            try {
                val result = decode<ApprovalRespondResult>(call(GatewayMethod.ApprovalRespond, params))
                if (result.resolved == 0L) {
                    return@withContext ApprovalResult(success = false, error = "No pending Approval: $approvalId")
                }
                val decided = if (approve) SessionStatus.Working else SessionStatus.Idle
                sessions[sessionId]?.let { record(it.withStatus(decided).copy(approvalId = null)) }
                ApprovalResult(success = true, approvalId = approvalId)
            } catch (failure: GatewayFailure) {
                ApprovalResult(success = false, error = failure.message)
            }
        }

    override suspend fun subscribeToChanges(onChange: (Session) -> Unit): () -> Unit {
        listeners += onChange
        return { listeners -= onChange }
    }

    private fun connect(): WebSocket {
        val request =
            Request
                .Builder()
                .url(endpoint)
                .header("Authorization", "Bearer $deviceToken")
                .build()
        return client.newWebSocket(request, Frames())
    }

    /** One JSON-RPC call against the device socket; returns its `result`. */
    private fun call(
        method: GatewayMethod,
        params: JsonObject = JsonObject(emptyMap()),
    ): JsonElement {
        val id = nextId.getAndIncrement()
        val reply = CompletableFuture<JsonElement>()
        pending[id] = reply
        return try {
            socket.send(
                buildJsonObject {
                    put("jsonrpc", JsonPrimitive("2.0"))
                    put("id", JsonPrimitive(id))
                    put("method", JsonPrimitive(method.wire))
                    put("params", params)
                }.toString(),
            )
            reply.get(RPC_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        } catch (timeout: TimeoutException) {
            throw GatewayFailure("Bifrost did not answer ${method.wire} in time", timeout)
        } catch (failure: ExecutionException) {
            throw GatewayFailure(failure.cause?.message ?: "Bifrost refused ${method.wire}", failure)
        } finally {
            pending.remove(id)
        }
    }

    private fun onFrame(text: String) {
        val frame = runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull() ?: return
        // Server events (gateway.ready and friends) carry no id and are not for us yet.
        val reply = (frame["id"] as? JsonPrimitive)?.longOrNull?.let(pending::remove) ?: return
        val error = frame["error"] as? JsonObject
        if (error == null) {
            reply.complete(frame["result"] ?: JsonNull)
        } else {
            reply.completeExceptionally(
                GatewayFailure(
                    error["message"]?.jsonPrimitive?.content ?: "Hermes refused the call",
                ),
            )
        }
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

    /** The socket listener: hands every text frame to [onFrame], wakes waiters on failure. */
    private inner class Frames : WebSocketListener() {
        override fun onMessage(
            webSocket: WebSocket,
            text: String,
        ) = onFrame(text)

        override fun onFailure(
            webSocket: WebSocket,
            t: Throwable,
            response: Response?,
        ) {
            val lost = GatewayFailure("Bifrost connection lost", t)
            pending.values.forEach { it.completeExceptionally(lost) }
            pending.clear()
        }
    }

    private companion object {
        /** A stuck Bifrost must not wedge the UI; the call fails and the caller shows why. */
        const val RPC_TIMEOUT_SECONDS = 15L

        /** The handshake waits for Bifrost to mint an upstream ticket; see [client]. */
        const val WS_READ_TIMEOUT_SECONDS = 30L

        /** Hermes adds fields within a version; the generated models carry what Heimdall reads. */
        val json = Json { ignoreUnknownKeys = true }
    }
}

private fun stringParams(vararg pairs: Pair<String, String>): JsonObject =
    buildJsonObject {
        pairs.forEach { (key, value) -> put(key, JsonPrimitive(value)) }
    }
