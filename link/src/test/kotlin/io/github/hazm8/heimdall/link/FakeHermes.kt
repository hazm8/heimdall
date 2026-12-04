package io.github.hazm8.heimdall.link

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener
import java.util.concurrent.ConcurrentHashMap

/**
 * The PC side of the seam for [BifrostConnectionTest]: it answers the nine allowlisted
 * methods from a fixed cast and refuses everything else, the way Bifrost would. It can
 * also raise an Approval, which Hermes does with a server→client request rather than an
 * answer to anything.
 */
internal class FakeHermes(
    /** Answer `prompt.submit` with this refusal reason, the way ADR-0003's proxy names one. */
    private val promptRefusal: String? = null,
    /** Refuse `projects.tree` the way an older Bifrost without the method would. */
    private val refuseProjects: Boolean = false,
    /** Answer every `session.resume` with this refusal, the way Bifrost denies a Viewer. */
    private val resumeRefusal: String? = null,
) : WebSocketListener() {
    private val cast =
        listOf(
            Row("s-1", "Companion voice pipeline", "idle", "14 passed"),
            Row("s-2", "Goonchive backend", "waiting", "Approval requested: pip install fastapi"),
            Row("s-3", "Chapter 3 draft", "working", "Reading the outline"),
        )

    /** True once the Device has said it answers server→client requests. */
    @Volatile
    var advertised: Boolean = false
        private set

    /** The Sessions this Device has attached to with `session.resume`. */
    private val attached = mutableSetOf<String>()

    /** How many `session.resume` calls named each Session; an attach is a join, not a poll. */
    private val resumeCalls = ConcurrentHashMap<String, Int>()

    /** How many times `session.resume` has named this Session. */
    fun resumes(sessionId: String): Int = resumeCalls[sessionId] ?: 0

    /** How many `prompt.submit` calls named each Session, admitted or refused. */
    private val submitCalls = ConcurrentHashMap<String, Int>()

    /** How many `prompt.submit` calls named this Session; a Prompt that never reached Hermes is 0. */
    fun submits(sessionId: String): Int = submitCalls[sessionId] ?: 0

    /** The last `prompt.submit` params, so a test can say what the wire carried. */
    @Volatile
    var lastSubmit: JsonObject? = null
        private set

    @Volatile
    private var socket: WebSocket? = null

    override fun onOpen(
        webSocket: WebSocket,
        response: Response,
    ) {
        socket = webSocket
    }

    /**
     * Raise an Approval the way Hermes does: a server→client request with an `srq-…` id of
     * its own and the queue's `request_id` inside it.
     */
    fun raiseApproval(
        sessionId: String,
        requestId: String,
    ) {
        socket?.send(
            buildJsonObject {
                put("jsonrpc", JsonPrimitive("2.0"))
                put("id", JsonPrimitive("srq-$requestId"))
                put("method", JsonPrimitive("approval"))
                put(
                    "params",
                    buildJsonObject {
                        put("session_id", JsonPrimitive(sessionId))
                        put("request_id", JsonPrimitive(requestId))
                        put("command", JsonPrimitive("rm -rf build"))
                        put(
                            "choices",
                            buildJsonArray {
                                add(JsonPrimitive("once"))
                                add(JsonPrimitive("deny"))
                            },
                        )
                    },
                )
            }.toString(),
        )
    }

    /** Close the device socket the way a restarting (or revoking) Bifrost would. */
    fun closeSocket(reason: String = "Bifrost restarting") {
        socket?.close(1001, reason)
    }

    /**
     * One handler per allowlisted method; anything else is refused the way Bifrost would.
     * Each handler gets the params too, because `prompt.submit`'s admission rules read them.
     */
    private val answers: Map<String, (Row?, JsonObject?) -> Any> =
        mapOf(
            "session.list" to { _, _ -> listing { it.stored() } },
            "session.active_list" to { _, _ -> listing { it.active() } },
            "client.capabilities" to
                {
                        _,
                        _,
                    ->
                    buildJsonObject { put("server_requests", buildJsonArray { add(JsonPrimitive("approval")) }) }
                },
            "session.history" to { session, _ -> talkingTo(session) { history(it) } },
            "session.resume" to
                { session, _ ->
                    session?.let { resumeCalls.merge(it.id, 1, Int::plus) }
                    if (resumeRefusal != null) {
                        Refused(resumeRefusal)
                    } else {
                        talkingTo(session) { row ->
                            attached += row.id
                            resumed(row)
                        }
                    }
                },
            "prompt.submit" to { session, params -> submitted(session, params) },
            "session.interrupt" to { _, _ -> buildJsonObject { put("status", JsonPrimitive("interrupted")) } },
            "projects.tree" to { _, _ -> projectTree() },
            "approval.respond" to
                { session, _ -> talkingTo(session) { buildJsonObject { put("resolved", JsonPrimitive(1)) } } },
        )

    override fun onMessage(
        webSocket: WebSocket,
        text: String,
    ) {
        socket = webSocket
        val request = Json.parseToJsonElement(text).jsonObject
        val method = request.getValue("method").jsonPrimitive.content
        if (method == "client.capabilities") advertised = true
        val params = request["params"] as? JsonObject
        val sessionId = params?.get("session_id")?.jsonPrimitive?.content
        val reply =
            answers[method]?.invoke(cast.firstOrNull { it.id == sessionId }, params) ?: Refused("method not allowed")
        webSocket.send(frame(request["id"], reply))
    }

    override fun onFailure(
        webSocket: WebSocket,
        t: Throwable,
        response: Response?,
    ) = Unit

    private fun listing(row: (Row) -> JsonObject): JsonObject =
        buildJsonObject { put("sessions", buildJsonArray { cast.forEach { add(row(it)) } }) }

    private fun talkingTo(
        session: Row?,
        reply: (Row) -> JsonObject,
    ): Any = if (session == null) Refused("unknown session") else reply(session)

    /**
     * `prompt.submit` admitted the way Hermes's gateway admits it
     * (`gateway/session_controls.py:submission()`): the connection must have attached to
     * the Session, and the call must name its request with `submission_id` (or `input_id`).
     * Neither rule is in the published `PromptSubmitParams`, so this fake enforces them
     * rather than trusting the contract to.
     */
    private fun submitted(
        session: Row?,
        params: JsonObject?,
    ): Any {
        session?.let { submitCalls.merge(it.id, 1, Int::plus) }
        val requestId = ((params?.get("submission_id") ?: params?.get("input_id")) as? JsonPrimitive)?.contentOrNull
        return when {
            promptRefusal != null -> Refused(promptRefusal)
            session == null -> Refused("unknown session")
            session.id !in attached -> Refused("permission_denied")
            requestId.isNullOrBlank() -> Refused("invalid_params")
            else -> {
                lastSubmit = params
                buildJsonObject {
                    put("status", JsonPrimitive("streaming"))
                    put("user_row_id", JsonPrimitive(7))
                }
            }
        }
    }

    /** The `projects.tree` answer: Bambi claims two Sessions, the Home bucket claims the third. */
    private fun projectTree(): Any =
        if (refuseProjects) {
            Refused("method not allowed")
        } else {
            buildJsonObject {
                put(
                    "projects",
                    buildJsonArray {
                        add(projectNode("p-bambi", "Bambi", listOf("s-1", "s-2")))
                        add(projectNode("home", "Home", listOf("s-3"), noProject = true))
                    },
                )
            }
        }

    /** One `projects.tree` node: a Project label and the Sessions it claims. */
    private fun projectNode(
        id: String,
        label: String,
        sessionIds: List<String>,
        noProject: Boolean = false,
    ): JsonObject =
        buildJsonObject {
            put("id", JsonPrimitive(id))
            put("label", JsonPrimitive(label))
            put("isNoProject", JsonPrimitive(noProject))
            put("sessionIds", buildJsonArray { sessionIds.forEach { add(JsonPrimitive(it)) } })
        }

    private fun history(session: Row): JsonObject =
        buildJsonObject {
            put("count", JsonPrimitive(2))
            put(
                "messages",
                buildJsonArray {
                    add(transcriptRow("user", "carry on with Heimdall", 1))
                    add(transcriptRow("assistant", "${session.title}: done", 2))
                },
            )
        }

    private fun resumed(session: Row): JsonObject =
        buildJsonObject {
            put("session_id", JsonPrimitive(session.id))
            put("message_count", JsonPrimitive(2))
            put("messages", buildJsonArray { })
            put("info", buildJsonObject { put("title", JsonPrimitive(session.title)) })
            // The canonical snapshot names no pending Approval: it arrives as a server
            // request instead, which is what the Approval test raises.
        }

    private fun frame(
        id: JsonElement?,
        reply: Any,
    ): String =
        buildJsonObject {
            put("jsonrpc", JsonPrimitive("2.0"))
            put("id", id ?: JsonPrimitive(0))
            if (reply is Refused) {
                // Bifrost's refusal shape: a Hermes-shaped error whose `data.reason`
                // names the rule that turned the call away (ADR-0003).
                put(
                    "error",
                    buildJsonObject {
                        put("code", JsonPrimitive(-32000))
                        put("message", JsonPrimitive("forbidden"))
                        put("data", buildJsonObject { put("reason", JsonPrimitive(reply.reason)) })
                    },
                )
            } else {
                put("result", reply as JsonObject)
            }
        }.toString()

    private fun transcriptRow(
        role: String,
        text: String,
        rowId: Int,
    ): JsonObject =
        buildJsonObject {
            put("role", JsonPrimitive(role))
            put("text", JsonPrimitive(text))
            put("row_id", JsonPrimitive(rowId))
            put("timestamp", JsonPrimitive(1_000 + rowId))
        }

    private fun Row.stored(): JsonObject =
        buildJsonObject {
            put("id", JsonPrimitive(id))
            put("title", JsonPrimitive(title))
            put("preview", JsonPrimitive(preview))
            put("started_at", JsonPrimitive(1_000))
            put("message_count", JsonPrimitive(2))
            put("source", JsonPrimitive("desktop"))
        }

    private fun Row.active(): JsonObject =
        buildJsonObject {
            put("current", JsonPrimitive(false))
            put("id", JsonPrimitive(id))
            put("last_active", JsonPrimitive(2_000))
            put("message_count", JsonPrimitive(2))
            put("model", JsonPrimitive("deepseek"))
            put("preview", JsonPrimitive(preview))
            put("session_key", JsonPrimitive(id))
            put("started_at", JsonPrimitive(1_000))
            put("status", JsonPrimitive(status))
            put("title", JsonPrimitive(title))
        }

    private class Row(
        val id: String,
        val title: String,
        val status: String,
        val preview: String,
    )

    private class Refused(
        val reason: String,
    )
}
