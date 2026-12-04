package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Assertions.fail
import org.junit.jupiter.api.Assumptions.assumeTrue
import org.junit.jupiter.api.Test

/**
 * The behaviour every [HermesGateway] adapter must show.
 *
 * Each adapter subclasses this and hands over a fresh gateway. If an adapter cannot
 * pass a test here, either the adapter or this contract is wrong; never silence it
 * inside the adapter, because the UI relies on all of them behaving alike.
 */
abstract class HermesGatewayContract {
    /** A gateway with no state shared with any other test. */
    protected abstract fun gateway(): HermesGateway

    @Test
    fun `stored Sessions have unique ids and at least one exists`() =
        runTest {
            val stored = gateway().listStoredSessions()

            assertTrue(stored.isNotEmpty(), "a gateway must offer at least one stored Session")
            assertEquals(stored.size, stored.map { it.id }.toSet().size, "Session ids must be unique")
        }

    @Test
    fun `live Sessions are the stored Sessions that are still live`() =
        runTest {
            val gateway = gateway()
            val stored = gateway.listStoredSessions()

            val live = gateway.listLiveSessions()
            val expected = stored.filter { it.status.isLive }

            assertEquals(expected.map { it.id }.toSet(), live.map { it.id }.toSet())
        }

    @Test
    fun `resuming a Session reports it as Working`() =
        runTest {
            val gateway = gateway()
            val target = gateway.listStoredSessions().first { it.status != SessionStatus.Working }

            val resumed = gateway.resumeSession(target.id)

            assertEquals(SessionStatus.Working, resumed.status)
            assertEquals(
                SessionStatus.Working,
                gateway.listStoredSessions().first { it.id == target.id }.status,
                "resuming must persist, not just return a copy",
            )
        }

    @Test
    fun `resuming an unknown Session throws`() =
        runTest {
            val failure = runCatching { gateway().resumeSession("no-such-session") }.exceptionOrNull()

            assertTrue(failure is IllegalArgumentException, "expected IllegalArgumentException, got $failure")
        }

    @Test
    fun `transcript of an unknown Session is a failed read, not an empty one`() =
        runTest {
            val result = gateway().getTranscript("no-such-session")

            assertTrue(result is TranscriptResult.Failed, "expected a failed read, got $result")
            assertFalse((result as TranscriptResult.Failed).reason.isBlank(), "a failed read must say why")
        }

    @Test
    fun `sending a Prompt to a stored Session succeeds`() =
        runTest {
            val gateway = gateway()
            val target = gateway.listStoredSessions().first()

            val result = gateway.sendPrompt(target.id, "hello")

            assertTrue(result.success, "a stored Session must accept a Prompt")
            assertNotNull(result.messageId)
        }

    @Test
    fun `sending a Prompt to a Working Session reaches the submit`() =
        runTest {
            val gateway = gateway()
            val working = gateway.listStoredSessions().first { it.status == SessionStatus.Working }

            val result = gateway.sendPrompt(working.id, "carry on")

            assertTrue(result.success, "a Working Session must accept a Prompt: ${result.error}")
            assertNotNull(result.messageId)
        }

    @Test
    fun `sending a Prompt to an unknown Session fails without throwing`() =
        runTest {
            val result = gateway().sendPrompt("no-such-session", "hello")

            assertFalse(result.success)
            assertNotNull(result.error, "a failed PromptResult must say why")
        }

    @Test
    fun `answering an Approval on an unknown Session fails without throwing`() =
        runTest {
            val result =
                gateway().answerApproval(
                    "no-such-session",
                    PendingApproval("approval-0", executionGeneration = 1),
                    approve = true,
                )

            assertFalse(result.success)
            assertNotNull(result.error, "a failed ApprovalResult must say why")
        }

    @Test
    fun `interrupting stops the Session working`() =
        runTest {
            val gateway = gateway()
            val target = gateway.listStoredSessions().first()

            gateway.resumeSession(target.id)
            gateway.interruptSession(target.id)

            val after = gateway.listStoredSessions().first { it.id == target.id }
            assertFalse(after.status == SessionStatus.Working, "an interrupted Session is no longer Working")
        }

    @Test
    fun `changes reach subscribers until they unsubscribe`() =
        runTest {
            val gateway = gateway()
            val ids = gateway.listStoredSessions().map { it.id }
            assumeTrue(ids.size >= 2, "needs two stored Sessions")

            val seen = mutableListOf<Session>()
            val unsubscribe = gateway.subscribeToChanges { seen += it }

            gateway.resumeSession(ids[0])
            assertTrue(seen.any { it.id == ids[0] }, "a change must reach the subscriber")

            seen.clear()
            unsubscribe()
            gateway.resumeSession(ids[1])
            assertTrue(seen.none { it.id == ids[1] }, "no changes may arrive after unsubscribing")
        }
}

/**
 * The rows of a successful Transcript read.
 *
 * A failed read is a test failure of its own, not an empty list: that confusion is
 * exactly what issue #58 is about.
 */
internal fun TranscriptResult.rows(): List<AgentMessage> =
    when (this) {
        is TranscriptResult.Read -> messages
        is TranscriptResult.Failed -> fail("expected a Transcript read, but it failed: $reason")
    }
