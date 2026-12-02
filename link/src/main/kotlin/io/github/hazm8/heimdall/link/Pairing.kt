package io.github.hazm8.heimdall.link

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * What the Thor gets back from `POST /pair` on Bifrost.
 *
 * A [Paired] carries everything the device needs to connect and nothing it must ask
 * for again; a [Refused] carries Bifrost's own sentence ("wrong Pairing Code"), which
 * is safe to show — it never contains a token.
 */
sealed interface Pairing {
    data class Paired(
        val endpoint: String,
        val token: String,
        val name: String,
        val role: String,
    ) : Pairing

    data class Refused(
        val message: String,
    ) : Pairing
}

/**
 * The one non-WebSocket route Bifrost exposes: exchange a Pairing Code for this
 * device's token. See ADR-0003.
 *
 * The address is what a person types on the Thor, so it is accepted with or without a
 * scheme and with or without a trailing `/ws`; only `host:port` matters.
 */
class BifrostPairing internal constructor(
    private val client: OkHttpClient,
) {
    constructor() : this(
        OkHttpClient
            .Builder()
            .connectTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build(),
    )

    suspend fun pair(
        address: String,
        code: String,
    ): Pairing =
        withContext(Dispatchers.IO) {
            val host = hostOf(address)
            if (host == null) return@withContext Pairing.Refused(ADDRESS_HELP)
            val trimmed = code.trim().uppercase()
            if (trimmed.length != PAIRING_CODE_LENGTH) {
                return@withContext Pairing.Refused("A Pairing Code is $PAIRING_CODE_LENGTH characters")
            }
            try {
                exchange(host, trimmed)
            } catch (failure: IOException) {
                Pairing.Refused("Cannot reach Bifrost at $host: ${failure.message ?: "no answer"}")
            } catch (failure: SerializationException) {
                Pairing.Refused("Bifrost at $host answered something that is not a pair reply: ${failure.message}")
            }
        }

    /** One `POST /pair`, parsed into either the token or Bifrost's own sentence. */
    private fun exchange(
        host: String,
        code: String,
    ): Pairing {
        val body = JsonObject(mapOf("code" to JsonPrimitive(code))).toString().toRequestBody(JSON)
        val request =
            Request
                .Builder()
                .url("http://$host/pair")
                .post(body)
                .build()
        return client.newCall(request).execute().use { response ->
            val frame = json.parseToJsonElement(response.body?.string().orEmpty()).jsonObject
            val problem = frame["error"]?.jsonPrimitive?.content.orEmpty()
            if (problem.isNotEmpty()) return@use Pairing.Refused(problem)
            val data = frame["data"]?.jsonObject
            val token = data?.get("token")?.jsonPrimitive?.content
            if (data == null || token.isNullOrEmpty()) return@use Pairing.Refused(NO_TOKEN)
            Pairing.Paired(
                endpoint = "ws://$host/ws",
                token = token,
                name = data["name"]?.jsonPrimitive?.content.orEmpty(),
                role = data["role"]?.jsonPrimitive?.content.orEmpty(),
            )
        }
    }

    private companion object {
        const val PAIRING_CODE_LENGTH = 10
        const val TIMEOUT_SECONDS = 10L
        const val ADDRESS_HELP = "Enter Bifrost's address, like 100.122.88.89:8790"
        const val NO_TOKEN = "Bifrost sent no device token"
        val JSON = "application/json".toMediaType()
        val json = Json { ignoreUnknownKeys = true }
    }
}

/** `host:port` from what someone typed, or null when there is nothing usable. */
internal fun hostOf(address: String): String? {
    val withoutScheme =
        address
            .trim()
            .removePrefix(
                "ws://",
            ).removePrefix("wss://")
            .removePrefix("http://")
            .removePrefix("https://")
    val host = withoutScheme.removeSuffix("/").removeSuffix("/ws").trim()
    return host.takeIf { it.isNotEmpty() && !it.contains(' ') }
}
