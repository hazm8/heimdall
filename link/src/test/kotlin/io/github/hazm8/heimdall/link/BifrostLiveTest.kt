package io.github.hazm8.heimdall.link

import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.TestInstance

/**
 * The real thing: pair against a running Bifrost, list Sessions through it, and send one
 * Prompt.
 *
 * Skipped unless `BIFROST_ADDRESS` (host:port) and `BIFROST_CODE` (from
 * `bifrost pair --name thor`) are set, because it needs the PC and its gateway; the
 * submit test also needs `BIFROST_SESSION`, because it sends a real Prompt. That submit
 * is the one check the pinned contract cannot make: Hermes's published
 * `PromptSubmitParams` omits the `submission_id` its gateway requires (issue #41).
 *
 * One Pairing Code admits one Device, so the class pairs once and every test shares the
 * connection: running the tests one at a time against one code would burn it on the first.
 */
@TestInstance(TestInstance.Lifecycle.PER_CLASS)
class BifrostLiveTest {
    /** The one paired connection, made by whichever test runs first. */
    private var connection: BifrostConnection? = null

    @Test
    fun `pairs and lists Sessions through the running Bifrost`() =
        runTest {
            val gateway = paired()
            val sessions = gateway.listStoredSessions()

            assertTrue(sessions.isNotEmpty(), "Bifrost answered but listed no Sessions")
            assertTrue(sessions.all { it.id.isNotEmpty() && it.title.isNotEmpty() })

            // Focus Mode's one call: a Transcript has to come back through the allowlist too.
            val transcripts = sessions.take(5).map { gateway.getTranscript(it.id).rows() }
            assertTrue(transcripts.any { it.isNotEmpty() }, "no Session returned a Transcript")
        }

    @Test
    fun `a Prompt sent through Bifrost is admitted, not refused`() =
        runTest {
            // A real turn in a real Session, so the operator names one they own.
            val sessionId = System.getenv("BIFROST_SESSION")
            assumeTrue(!sessionId.isNullOrBlank(), "set BIFROST_SESSION to a Session you own: this sends a real Prompt")
            val gateway = paired()

            val result = gateway.sendPrompt(sessionId!!, "Heimdall live check: reply with the single word ok")

            assertTrue(result.success, "the gateway refused the submit: ${result.error}")
            assertFalse(
                result.error?.contains("invalid_params") == true || result.error?.contains("permission_denied") == true,
                "a submit that carries its identity and attaches first is not refused: ${result.error}",
            )
        }

    /** A connection through a real Bifrost, or a skipped test when the PC is not set up. */
    private suspend fun paired(): BifrostConnection =
        connection ?: run {
            val address = System.getenv("BIFROST_ADDRESS")
            val code = System.getenv("BIFROST_CODE")
            assumeTrue(address != null && code != null, "set BIFROST_ADDRESS and BIFROST_CODE to run this")

            val paired = BifrostPairing().pair(address!!, code!!)
            assertTrue(paired is Pairing.Paired, "pairing said: $paired")
            paired as Pairing.Paired
            assertTrue(paired.token.isNotEmpty())
            assertTrue(paired.endpoint.startsWith("ws://"))
            BifrostConnection(paired.endpoint, paired.token).also { connection = it }
        }
}
