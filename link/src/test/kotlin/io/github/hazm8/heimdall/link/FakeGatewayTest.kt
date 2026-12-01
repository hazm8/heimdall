package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.SessionStatus
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class FakeGatewayTest : HermesGatewayContract() {
    override fun gateway(): HermesGateway = FakeGateway(now = { CURRENT_TIME })

    @Test
    fun `seeded Sessions show every status`() =
        runTest {
            val statuses = gateway().listStoredSessions().map { it.status }.toSet()

            assertEquals(SessionStatus.entries.toSet(), statuses)
        }

    @Test
    fun `a Prompt joins the Transcript`() =
        runTest {
            val gateway = gateway()
            val target = gateway.listStoredSessions().first()
            val before = gateway.getTranscript(target.id).size

            gateway.sendPrompt(target.id, "carry on with Heimdall")

            val transcript = gateway.getTranscript(target.id)
            assertEquals(before + 1, transcript.size)
            assertEquals("carry on with Heimdall", transcript.last().content)
        }

    private companion object {
        /** A fixed clock: seeded timestamps must not depend on when the test runs. */
        const val CURRENT_TIME = 1_000_000L
    }
}
