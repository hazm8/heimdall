package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.link.ConnectionState.NotConnected.Reason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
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
import org.junit.jupiter.api.Assertions.assertNotNull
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
    fun `a submit attaches first, because the gateway refuses a connection it has not seen`() =
        runTest {
            // No listing or resume first: the adapter has to attach inside sendPrompt, the
            // way the Deck's first send arrives on a fresh connection.
            val result = gateway().sendPrompt("s-1", "hello")

            assertTrue(result.success, "the gateway refused the submit: ${result.error}")
        }

    /**
     * A Session the listing already joined needs no second resume to be prompted.
     *
     * `session.resume` is Operator-only (ADR-0003), so a redundant attach is at best a wasted
     * round trip and at worst the refusal that made a Working Session look unpromptable (#62).
     * The submit must stand on the join the listing already made.
     */
    @Test
    fun `a Prompt to a Session this connection already joined sends no second resume`() =
        runTest {
            val gateway = gateway()
            gateway.listStoredSessions()
            assertEquals(1, hermes.resumes("s-3"), "listing must join each live Session once")

            val result = gateway.sendPrompt("s-3", "carry on")

            assertTrue(result.success, "a Working Session must accept a Prompt: ${result.error}")
            assertEquals(1, hermes.resumes("s-3"), "an already-joined Session needs no resume to be prompted")
        }

    /** A refused attach is the Prompt's own error, in Bifrost's words, and nothing is submitted. */
    @Test
    fun `a refused attach names its reason and sends no Prompt`() =
        runTest {
            server.shutdown()
            hermes = FakeHermes(resumeRefusal = "forbidden")
            server = serve(hermes)

            val result = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN).sendPrompt("s-3", "hello")

            assertFalse(result.success)
            assertEquals("forbidden", result.error)
            assertEquals(
                0,
                hermes.submits("s-3"),
                "a Prompt must not reach Hermes from a connection that never attached",
            )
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
    fun `a refused transcript read carries the PC's reason, not an empty Transcript`() =
        runTest {
            server.shutdown()
            server = serve(FakeHermes(historyRefusal = "not_found"))

            val result = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN).getTranscript("s-1")

            assertEquals(TranscriptResult.Failed("not_found"), result)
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

    /**
     * The socket is replaceable: what Bifrost closes is discarded, and the next dial
     * is a new upgrade on the same stored endpoint — never a frame into the old socket.
     */
    @Test
    fun `a socket Bifrost closes is discarded and replaced by a new one`() =
        runBlocking {
            val connection = reconnecting(server)
            connection.listStoredSessions()
            assertEquals(1, server.requestCount)

            hermes.closeSocket()

            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Reconnecting } }
            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Connected } }

            assertEquals(2, server.requestCount, "the replacement must be a new upgrade")
            assertTrue(connection.listStoredSessions().isNotEmpty(), "the new socket carries calls again")
        }

    /** A socket that dies without a close frame puts the link into the dial loop. */
    @Test
    fun `a failed socket starts the dial loop`() =
        runBlocking {
            val connection = reconnecting(server)
            connection.listStoredSessions()

            server.shutdown()

            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Reconnecting } }
            // Bifrost is gone, so the ladder keeps trying; only a live Bifrost ends it.
            delay(WAIT_MS * 2)
            assertTrue(connection.connection.value is ConnectionState.Reconnecting)
        }

    /** A dial Bifrost refuses is retried on the ladder, and a later one gets through. */
    @Test
    fun `a refused dial is retried until Bifrost answers`() =
        runBlocking {
            var refusing = false
            server.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        if (refusing) {
                            MockResponse().setResponseCode(503)
                        } else {
                            MockResponse().withWebSocketUpgrade(hermes)
                        }
                }
            val connection = reconnecting(server)
            connection.listStoredSessions()

            refusing = true
            hermes.closeSocket()
            withTimeout(AWAIT_MS) {
                connection.connection.first { it is ConnectionState.Reconnecting && it.attempt >= 2 }
            }

            refusing = false
            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Connected } }
            assertTrue(connection.listStoredSessions().isNotEmpty())
        }

    /** A call made while the link is down must not go into the dead socket. */
    @Test
    fun `a call made while the link is down waits for the replacing socket`() =
        runBlocking {
            val connection = reconnecting(server)
            connection.listStoredSessions()

            hermes.closeSocket()
            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Reconnecting } }

            assertTrue(connection.listStoredSessions().isNotEmpty())
            assertEquals(2, server.requestCount)
        }

    /** A revoked Device is refused at the upgrade: no retry, and the app goes to Setup. */
    @Test
    fun `a 401 at the upgrade is NotConnected for good`() =
        runBlocking {
            server.shutdown()
            server =
                MockWebServer().apply {
                    dispatcher =
                        object : Dispatcher() {
                            override fun dispatch(request: RecordedRequest): MockResponse =
                                MockResponse().setResponseCode(401)
                        }
                    start()
                }
            val connection = reconnecting(server)

            assertNotNull(runCatching { connection.listStoredSessions() }.exceptionOrNull())
            assertEquals(ConnectionState.NotConnected(Reason.Revoked), connection.connection.value)

            delay(REVOKED_SETTLE_MS)
            assertEquals(1, server.requestCount, "a revoked Device must not be retried")
        }

    /** Bifrost can also revoke by closing the live socket with that reason. */
    @Test
    fun `a socket closed as revoked is never retried`() =
        runBlocking {
            val connection = reconnecting(server)
            connection.listStoredSessions()

            hermes.closeSocket("this device was revoked")

            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.NotConnected } }
            assertEquals(ConnectionState.NotConnected(Reason.Revoked), connection.connection.value)

            delay(REVOKED_SETTLE_MS)
            assertEquals(1, server.requestCount)
        }

    /** "Try now" is the one way out of Not connected: dial immediately, reset the ladder. */
    @Test
    fun `Try now dials at once from Not connected`() =
        runBlocking {
            var refusing = true
            server.dispatcher =
                object : Dispatcher() {
                    override fun dispatch(request: RecordedRequest): MockResponse =
                        if (refusing) {
                            MockResponse().setResponseCode(503)
                        } else {
                            MockResponse().withWebSocketUpgrade(hermes)
                        }
                }
            val connection = reconnecting(server)

            assertNotNull(runCatching { connection.listStoredSessions() }.exceptionOrNull())
            assertTrue(connection.connection.value is ConnectionState.NotConnected)

            refusing = false
            connection.tryNow()

            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Connected } }
            assertTrue(connection.listStoredSessions().isNotEmpty())
        }

    /**
     * A call Bifrost forwards and never answers is not a slow call: it is a socket
     * that is not carrying replies, so it is condemned and replaced (#59). Leaving
     * it in place stranded the Thor on "Not connected" with no way back, because
     * every later call — and Retry — reused the same silent socket.
     */
    @Test
    fun `a call that is never answered condemns the socket`() =
        runBlocking {
            val connection = reconnecting(server)
            connection.listStoredSessions()
            assertEquals(1, server.requestCount)

            hermes.silent += GatewayMethod.SessionList.wire
            val failure = runCatching { connection.listStoredSessions() }.exceptionOrNull()

            assertNotNull(failure)
            assertEquals("Bifrost did not answer session.list in time", failure?.message)
            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Reconnecting } }

            hermes.silent -= GatewayMethod.SessionList.wire
            withTimeout(AWAIT_MS) { connection.connection.first { it is ConnectionState.Connected } }

            assertEquals(2, server.requestCount, "the silent socket must be replaced, not reused")
            assertTrue(connection.listStoredSessions().isNotEmpty(), "the replacing socket carries the listing")
        }

    /**
     * A submit that is never answered fails as that submit, and the link heals
     * behind it: the Deck shows Hermes's silence rather than a dead button (#59).
     */
    @Test
    fun `an unanswered submit is reported as an unanswered call`() =
        runBlocking {
            val connection = reconnecting(server)
            connection.listStoredSessions()

            hermes.silent += GatewayMethod.PromptSubmit.wire
            val result = connection.sendPrompt("s-1", "hello")

            assertFalse(result.success)
            assertEquals("Bifrost did not answer prompt.submit in time", result.error)
            val replaced =
                withTimeout(AWAIT_MS) {
                    connection.connection.first { it is ConnectionState.Reconnecting }
                }
            assertTrue(replaced is ConnectionState.Reconnecting, "a silent submit is a sick socket, not a dead Deck")
        }

    /** A connection whose waits are short enough for a test, and whose threads outlive runTest. */
    private fun reconnecting(server: MockWebServer): BifrostConnection =
        BifrostConnection(
            server.url("/").toString(),
            DEVICE_TOKEN,
            ReconnectBackoff(jitter = { 0.0 }, ladder = longArrayOf(WAIT_MS, WAIT_MS)),
            CoroutineScope(Dispatchers.IO),
            RPC_TIMEOUT_MS,
        )

    private companion object {
        const val DEVICE_TOKEN = "test-device-token"
        const val WAITING = "s-2"
        const val APPROVAL_ID = "req-7"
        const val CALLBACK_SECONDS = 5L

        /** Exactly what the session authority answers `approval.respond` with. */
        val CANONICAL_APPROVAL_PARAMS = setOf("session_id", "execution_generation", "prompt_id", "choice")

        /** The wait between dials in these tests; long enough to observe Reconnecting. */
        const val WAIT_MS = 250L

        /** How long a test waits for the link to report a state. */
        const val AWAIT_MS = 10_000L

        /** How long a revoked test watches for a dial that must never happen. */
        const val REVOKED_SETTLE_MS = 400L

        /** The reply budget in these tests: short, so a silent socket is noticed fast. */
        const val RPC_TIMEOUT_MS = 300L
    }
}
