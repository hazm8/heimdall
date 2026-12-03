package io.github.hazm8.heimdall.link

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

/** The Thor side of Bifrost's `POST /pair` (ADR-0003). */
class PairingTest {
    private val bifrost = MockWebServer()

    @BeforeEach
    fun start() = bifrost.start()

    @AfterEach
    fun stop() = bifrost.shutdown()

    private fun address() =
        bifrost
            .url("/")
            .toString()
            .removePrefix("http://")
            .removeSuffix("/")

    @Test
    fun `a good code comes back with the token and the socket it opens`() =
        runTest {
            bifrost.enqueue(
                MockResponse().setBody(
                    """{"error":"","data":{"token":"abc123","name":"thor","role":"operator"}}""",
                ),
            )

            val paired = BifrostPairing().pair("  ws://${address()}/ws ", "8fycuhhpqw") as Pairing.Paired

            assertEquals("abc123", paired.token)
            assertEquals("thor", paired.name)
            assertEquals("operator", paired.role)
            assertEquals("ws://${address()}/ws", paired.endpoint)
            val request = bifrost.takeRequest()
            assertEquals("/pair", request.path)
            assertEquals("""{"code":"8FYCUHHPQW"}""", request.body.readUtf8())
        }

    @Test
    fun `a refused code keeps Bifrost's sentence`() =
        runTest {
            bifrost.enqueue(
                MockResponse().setResponseCode(403).setBody("""{"error":"wrong Pairing Code","data":null}"""),
            )

            val refused = BifrostPairing().pair(address(), "AAAAAAAAAA") as Pairing.Refused

            assertEquals("wrong Pairing Code", refused.message)
        }

    @Test
    fun `an unreachable PC is a refusal, not a crash`() =
        runTest {
            bifrost.shutdown()

            val refused = BifrostPairing().pair(address(), "AAAAAAAAAA") as Pairing.Refused

            assertTrue(refused.message.startsWith("Cannot reach Bifrost at"))
        }

    @Test
    fun `a short code never reaches the network`() =
        runTest {
            val refused = BifrostPairing().pair(address(), "ABC") as Pairing.Refused

            assertTrue(refused.message.contains("10 characters"))
            assertEquals(0, bifrost.requestCount)
        }

    @Test
    fun `hostOf strips what people paste`() {
        assertEquals("100.122.88.89:8790", hostOf("100.122.88.89:8790"))
        assertEquals("100.122.88.89:8790", hostOf("ws://100.122.88.89:8790/ws"))
        assertEquals("100.122.88.89:8790", hostOf("http://100.122.88.89:8790/"))
        assertEquals(null, hostOf("   "))
    }

    @Test
    fun `a code reads in upper case, and only in letters and digits`() {
        assertEquals("8FYCUHHPQW", Pairing.normalise("8fycuhhpqw"))
        assertEquals("8FYCUHHPQW", Pairing.normalise("8FycuHhpQw"))
        // What a person adds by accident is not part of a Code.
        assertEquals("8FYCUHHPQW", Pairing.normalise(" 8fycu hhpqw "))
        assertEquals("8FYCUHHPQW", Pairing.normalise("8fycu-hhpqw"))
    }

    @Test
    fun `a code is whole at ten characters, and not before`() {
        assertFalse(Pairing.isComplete("8FYCUHHPQ"))
        assertTrue(Pairing.isComplete("8FYCUHHPQW"))
        // Nothing is cut away to make a too-long code fit: it is not a code.
        assertFalse(Pairing.isComplete("8FYCUHHPQWE"))
    }

    @Test
    fun `the field, the button and the request judge the same keystrokes`() {
        val typed = " 8fycu-hhpqw "
        val whatTheFieldShows = Pairing.normalise(typed)
        assertTrue(Pairing.isComplete(whatTheFieldShows))
        // The request sends what the field shows, so the Code cannot change in flight.
        assertEquals(whatTheFieldShows, Pairing.normalise(whatTheFieldShows))
        assertEquals(Pairing.CODE_LENGTH, whatTheFieldShows.length)
    }
}
