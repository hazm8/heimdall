package io.github.hazm8.heimdall.link

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.Response
import okhttp3.WebSocket
import okhttp3.WebSocketListener

/**
 * The PC side of the seam for [BifrostConnectionTest]: it answers the eight allowlisted
 * methods from a fixed cast and refuses everything else, the way Bifrost would.
 */
internal class FakeHermes(
    /** Refuse `projects.tree` the way an older Bifrost without the method would. */
    private val refuseProjects: Boolean = false,
) : WebSocketListener() {
    private val cast =
        listOf(
            Row("s-1", "Companion voice pipeline", "idle", "14 passed"),
            Row("s-2", "Goonchive backend", "waiting", "Approval requested: pip install fastapi"),
            Row("s-3", "Chapter 3 draft", "working", "Reading the outline"),
        )

    private val listings: Map<String, (Row) -> JsonObject> =
        mapOf(
            "session.list" to { row -> row.stored() },
            "session.active_list" to { row -> row.active() },
        )

    override fun onMessage(
        webSocket: WebSocket,
        text: String,
    ) {
        val request = Json.parseToJsonElement(text).jsonObject
        val method = request.getValue("method").jsonPrimitive.content
        val sessionId = (request["params"] as? JsonObject)?.get("session_id")?.jsonPrimitive?.content
        webSocket.send(frame(request["id"], answer(method, cast.firstOrNull { it.id == sessionId })))
    }

    override fun onFailure(
        webSocket: WebSocket,
        t: Throwable,
        response: Response?,
    ) = Unit

    private fun answer(
        method: String,
        session: Row?,
    ): Any =
        listings[method]?.let { listing ->
            buildJsonObject { put("sessions", buildJsonArray { cast.forEach { add(listing(it)) } }) }
        } ?: sessionAnswer(method, session)

    /** The per-Session half of [answer]: everything that is not one of the two listings. */
    private fun sessionAnswer(
        method: String,
        session: Row?,
    ): Any =
        when (method) {
            "projects.tree" -> projectTree()
            "session.history" -> talkingTo(session) { history(it) }
            "session.resume" -> talkingTo(session) { resumed(it) }
            "prompt.submit" ->
                talkingTo(session) {
                    buildJsonObject {
                        put("status", JsonPrimitive("streaming"))
                        put("user_row_id", JsonPrimitive(7))
                    }
                }
            "session.interrupt" -> buildJsonObject { put("status", JsonPrimitive("interrupted")) }
            "approval.respond" -> talkingTo(session) { buildJsonObject { put("resolved", JsonPrimitive(1)) } }
            else -> Refused("method not allowed")
        }

    private fun talkingTo(
        session: Row?,
        reply: (Row) -> JsonObject,
    ): Any = if (session == null) Refused("unknown session") else reply(session)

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
        }

    private fun frame(
        id: JsonElement?,
        reply: Any,
    ): String =
        buildJsonObject {
            put("jsonrpc", JsonPrimitive("2.0"))
            put("id", id ?: JsonPrimitive(0))
            if (reply is Refused) {
                put(
                    "error",
                    buildJsonObject {
                        put("code", JsonPrimitive(-32000))
                        put("message", JsonPrimitive(reply.reason))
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
