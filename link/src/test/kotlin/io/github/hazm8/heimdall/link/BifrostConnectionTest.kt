package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit

/**
 * [BifrostConnection] against a local fake server: a real WebSocket, real JSON-RPC
 * frames, a seeded cast and no PC. It runs the same [HermesGatewayContract] as
 * [FakeGateway], plus what only a socket can show.
 */
class BifrostConnectionTest : HermesGatewayContract() {
    private lateinit var server: MockWebServer

    /** The PC reachable through the fake server, so a test can raise an Approval. */
    private var hermes = FakeHermes()

    @BeforeEach
    fun serveBifrost() {
        hermes = FakeHermes()
        server = serve(hermes)
    }

    @AfterEach
    fun stopServer() {
        server.shutdown()
    }

    override fun gateway(): HermesGateway = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN)

    /** A fresh Bifrost serving [hermes], for a test that needs the suite's usual cast changed. */
    private fun serve(hermes: FakeHermes): MockWebServer =
        MockWebServer().apply {
            dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        MockResponse().withWebSocketUpgrade(hermes)
                }
            start()
        }

    @Test
    fun `the device token travels on the upgrade and nothing else identifies the Device`() =
        runTest {
            gateway().listStoredSessions()

            val upgrade = server.takeRequest()
            assertEquals("Bearer $DEVICE_TOKEN", upgrade.getHeader("Authorization"))
        }

    @Test
    fun `an unknown Session's resume is refused, not guessed`() =
        runTest {
            val failure = runCatching { gateway().resumeSession("no-such-session") }.exceptionOrNull()

            assertEquals(IllegalArgumentException::class.java, failure?.javaClass)
            // Hermes's own reason reaches the caller; naming it "unknown" here would
            // hide a resume refused for some other cause (see GLOSSARY.md:Refusal).
            assertEquals("unknown session", failure?.message)
        }

    @Test
    fun `a submit attaches first, because the gateway refuses a connection it has not seen`() =
        runTest {
            // No listing or resume first: the adapter has to attach inside sendPrompt, the
            // way the Deck's first send arrives on a fresh connection.
            val result = gateway().sendPrompt("s-1", "hello")

            assertTrue(result.success, "the gateway refused the submit: ${result.error}")
        }

    @Test
    fun `each submit names its request, because the gateway refuses an anonymous one`() =
        runTest {
            val gateway = gateway()

            gateway.sendPrompt("s-1", "hello")
            val first =
                hermes.lastSubmit
                    ?.get("submission_id")
                    ?.jsonPrimitive
                    ?.contentOrNull
            gateway.sendPrompt("s-1", "again")
            val second =
                hermes.lastSubmit
                    ?.get("submission_id")
                    ?.jsonPrimitive
                    ?.contentOrNull

            assertFalse(first.isNullOrBlank(), "the gateway answers a submit with no submission_id: invalid_params")
            assertFalse(second.isNullOrBlank(), "the gateway answers a submit with no submission_id: invalid_params")
            assertNotEquals(first, second, "two submits are two admissions, not one")
        }

    @Test
    fun `a refusal's reason reaches the caller verbatim, not paraphrased`() =
        runTest {
            server.shutdown()
            server = serve(FakeHermes(promptRefusal = "permission_denied"))

            val result = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN).sendPrompt("s-1", "hello")

            assertFalse(result.success)
            assertEquals("permission_denied", result.error)
        }

    @Test
    fun `the Device answers server requests before it asks for anything`() =
        runTest {
            gateway().listStoredSessions()

            assertTrue(hermes.advertised, "Hermes withholds every Approval from a Device that never said so")
        }

    @Test
    fun `an Approval raised on the PC reaches the Deck with the id it must answer`() =
        runTest {
            val gateway = gateway()
            val reached = CompletableFuture<Session>()
            gateway.subscribeToChanges { if (it.approvalId == REQUEST_ID) reached.complete(it) }
            gateway.listStoredSessions()

            hermes.raiseApproval("s-2", REQUEST_ID)

            val session = reached.get(CALLBACK_SECONDS, TimeUnit.SECONDS)
            assertEquals(SessionStatus.Waiting, session.status)
            assertEquals(REQUEST_ID, session.approvalId)
        }

    @Test
    fun `a Session carries the Project projects tree places it in`() =
        runTest {
            val projects = gateway().listStoredSessions().map { it.project }

            // s-3 is in the tree's Home bucket, which is not a Project: it stays ungrouped.
            assertEquals(listOf("Bambi", "Bambi", null), projects)
        }

    @Test
    fun `a refused projects tree still lists every Session`() =
        runTest {
            val gateway = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN)
            server.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        MockResponse().withWebSocketUpgrade(FakeHermes(refuseProjects = true))
                }

            val stored = gateway.listStoredSessions()

            assertEquals(3, stored.size, "grouping is a nicety; the listing must survive without it")
            assertTrue(stored.all { it.project == null })
        }

    private companion object {
        const val DEVICE_TOKEN = "test-device-token"
        const val REQUEST_ID = "req-7"
        const val CALLBACK_SECONDS = 5L
    }
}
