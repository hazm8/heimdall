package io.github.hazm8.heimdall.link

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import okhttp3.mockwebserver.RecordedRequest
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/**
 * [BifrostConnection] against a local fake server: a real WebSocket, real JSON-RPC
 * frames, a seeded cast and no PC. It runs the same [HermesGatewayContract] as
 * [FakeGateway], plus what only a socket can show.
 */
class BifrostConnectionTest : HermesGatewayContract() {
    private val server = MockWebServer()

    @BeforeEach
    fun serveBifrost() {
        server.dispatcher =
            object : Dispatcher() {
                override fun dispatch(request: RecordedRequest): MockResponse =
                    MockResponse().withWebSocketUpgrade(FakeHermes())
            }
        server.start()
    }

    @AfterEach
    fun stopServer() {
        server.shutdown()
    }

    override fun gateway(): HermesGateway = BifrostConnection(server.url("/").toString(), DEVICE_TOKEN)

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
    }
}
