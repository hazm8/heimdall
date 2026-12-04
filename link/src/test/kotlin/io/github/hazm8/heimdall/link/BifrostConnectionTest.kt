package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.jsonPrimitive
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotEquals
import org.junit.jupiter.api.Assertions.assertNull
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
    fun `an Approval raised on the PC reaches the Deck with the prompt it must answer`() =
        runTest {
            val gateway = gateway()
            gateway.listStoredSessions()

            val session = raiseAndAwait(gateway, WAITING)

            assertEquals(SessionStatus.Waiting, session.status)
            assertEquals(PendingApproval(APPROVAL_ID, FakeHermes.GENERATION), session.pendingApproval)
        }

    @Test
    fun `Approving answers approval respond with the authority's exact key set and once`() =
        runTest {
            val gateway = gateway()
            gateway.listStoredSessions()
            val approved = raiseAndAwait(gateway, WAITING)

            val result = gateway.answerApproval(WAITING, approved.pendingApproval!!, approve = true)

            assertTrue(result.success, result.error)
            // AuthorityConnection.respond refuses any key set but this one (invalid_params),
            // so an extra or missing key is a refusal, not a lenient answer.
            assertEquals(CANONICAL_APPROVAL_PARAMS, hermes.answered?.keys)
            assertEquals(
                WAITING,
                hermes.answered
                    ?.get("session_id")
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals(
                APPROVAL_ID,
                hermes.answered
                    ?.get("prompt_id")
                    ?.jsonPrimitive
                    ?.content,
            )
            assertEquals(
                "3",
                hermes.answered
                    ?.get("execution_generation")
                    ?.jsonPrimitive
                    ?.content,
            )
            // "approve" is not one of the authority's choices; allow-once is "once".
            assertEquals(
                "once",
                hermes.answered
                    ?.get("choice")
                    ?.jsonPrimitive
                    ?.content,
            )
        }

    @Test
    fun `Denying answers with the authority's deny choice`() =
        runTest {
            val gateway = gateway()
            gateway.listStoredSessions()
            val waiting = raiseAndAwait(gateway, WAITING)

            gateway.answerApproval(WAITING, waiting.pendingApproval!!, approve = false)

            assertEquals(
                "deny",
                hermes.answered
                    ?.get("choice")
                    ?.jsonPrimitive
                    ?.content,
            )
        }

    @Test
    fun `approval settled clears the Approval the Deck is showing`() =
        runTest {
            val gateway = gateway()
            gateway.listStoredSessions()
            raiseAndAwait(gateway, WAITING)

            val cleared = CompletableFuture<Session>()
            gateway.subscribeToChanges { if (it.id == WAITING && it.pendingApproval == null) cleared.complete(it) }
            hermes.settleApproval(WAITING, APPROVAL_ID)

            val session = cleared.get(CALLBACK_SECONDS, TimeUnit.SECONDS)
            assertNotEquals(SessionStatus.Waiting, session.status, "the Approval is gone, so Waiting is over")
        }

    @Test
    fun `an Approval already pending when the Session is attached still reaches the Deck`() =
        runTest {
            server.shutdown()
            val approval = PendingApproval(APPROVAL_ID, FakeHermes.GENERATION)
            server = serve(FakeHermes(pendingOnResume = mapOf(WAITING to approval)))

            val attached = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN).listStoredSessions()

            // The resume snapshot's `prompts` names it; the Session is Waiting and answerable.
            val waiting = attached.first { it.id == WAITING }
            assertEquals(SessionStatus.Waiting, waiting.status)
            assertEquals(approval, waiting.pendingApproval)
        }

    @Test
    fun `a resume that names no pending Approval drops the one remembered`() =
        runTest {
            server.shutdown()
            val pending = mutableMapOf(WAITING to PendingApproval(APPROVAL_ID, FakeHermes.GENERATION))
            server = serve(FakeHermes(pendingOnResume = pending))
            val gateway = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN)

            assertEquals(APPROVAL_ID, gateway.resumeSession(WAITING).pendingApproval?.promptId)
            // It settled while this Device was away, so the snapshot now names nothing.
            pending.clear()
            val resumed = gateway.resumeSession(WAITING)

            assertNull(resumed.pendingApproval)
            assertNull(gateway.listStoredSessions().first { it.id == WAITING }.pendingApproval)
        }

    @Test
    fun `an Approval pending on resume survives the next listing`() =
        runTest {
            server.shutdown()
            val approval = PendingApproval(APPROVAL_ID, FakeHermes.GENERATION)
            server = serve(FakeHermes(pendingOnResume = mapOf(WAITING to approval)))
            val gateway = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN)

            assertEquals(approval, gateway.resumeSession(WAITING).pendingApproval)
            // The 2 s re-list rewrites sessions from the connection's own map.
            assertEquals(approval, gateway.listStoredSessions().first { it.id == WAITING }.pendingApproval)
        }

    /** The Session [sessionId] after an Approval for it is raised, as its subscribers see it. */
    private suspend fun raiseAndAwait(
        gateway: HermesGateway,
        sessionId: String,
    ): Session {
        val reached = CompletableFuture<Session>()
        gateway.subscribeToChanges {
            if (it.id == sessionId &&
                it.pendingApproval?.promptId == APPROVAL_ID
            ) {
                reached.complete(it)
            }
        }
        hermes.raiseApproval(sessionId, APPROVAL_ID)
        return reached.get(CALLBACK_SECONDS, TimeUnit.SECONDS)
    }

    private companion object {
        const val DEVICE_TOKEN = "test-device-token"
        const val WAITING = "s-2"
        const val APPROVAL_ID = "req-7"
        const val CALLBACK_SECONDS = 5L

        /** Exactly what the session authority answers `approval.respond` with. */
        val CANONICAL_APPROVAL_PARAMS = setOf("session_id", "execution_generation", "prompt_id", "choice")
    }
}
