package io.github.hazm8.heimdall.link

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/**
 * The real thing: pair against a running Bifrost and list Sessions through it.
 *
 * Skipped unless `BIFROST_ADDRESS` (host:port) and `BIFROST_CODE` (from
 * `bifrost pair --name thor`) are set, because it needs the PC and its gateway.
 */
class BifrostLiveTest {
    @Test
    fun `pairs and lists Sessions through the running Bifrost`() =
        runTest {
            val address = System.getenv("BIFROST_ADDRESS")
            val code = System.getenv("BIFROST_CODE")
            assumeTrue(address != null && code != null, "set BIFROST_ADDRESS and BIFROST_CODE to run this")

            val paired = BifrostPairing().pair(address!!, code!!)
            assertTrue(paired is Pairing.Paired, "pairing said: $paired")
            paired as Pairing.Paired
            assertTrue(paired.token.isNotEmpty())
            assertTrue(paired.endpoint.startsWith("ws://"))

            val sessions = BifrostConnection(paired.endpoint, paired.token).listStoredSessions()

            assertTrue(sessions.isNotEmpty(), "Bifrost answered but listed no Sessions")
            assertTrue(sessions.all { it.id.isNotEmpty() && it.title.isNotEmpty() })
        }
}
