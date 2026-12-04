package io.github.hazm8.heimdall.ui

import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.core.Session
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.link.ConnectionState
import io.github.hazm8.heimdall.link.FakeGateway
import io.github.hazm8.heimdall.link.HermesGateway
import io.github.hazm8.heimdall.link.TranscriptResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The app's half of issue #37: the screens follow the link's own state, keep what the
 * user was reading while it is down, and refuse rather than queue. No Thor needed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectionLifecycleTest {
    @Test
    fun `the three link states reach the top screen`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SwitchableLink().apply { state.value = ConnectionState.Connecting }
            val app = HeimdallAppState(link, backgroundScope)

            assertEquals(TopScreenMode.Connecting, app.topScreenMode)

            link.state.value = ConnectionState.Reconnecting(3)
            assertEquals(TopScreenMode.Reconnecting, app.topScreenMode)
            assertEquals("Reconnecting to Bifrost… try 3", app.linkProblem)

            link.state.value =
                ConnectionState.NotConnected(
                    ConnectionState.NotConnected.Reason.Unreachable("Bifrost is not answering"),
                )
            assertEquals(TopScreenMode.NotConnected, app.topScreenMode)
            assertEquals("Bifrost is not answering", app.linkProblem)

            link.state.value = ConnectionState.Connected
            assertEquals(TopScreenMode.Live, app.topScreenMode)
            assertNull(app.linkProblem)
        }

    @Test
    fun `a revoked Device leaves for Setup`() =
        runTest(UnconfinedTestDispatcher()) {
            var revoked = 0
            val link = SwitchableLink()
            val app = HeimdallAppState(link, backgroundScope, onRevoked = { revoked++ })

            link.state.value = ConnectionState.NotConnected(ConnectionState.NotConnected.Reason.Revoked)

            assertEquals(1, revoked, "revocation must leave for Setup exactly once")
            assertEquals(REVOKED_NOTICE, app.linkProblem)
        }

    @Test
    fun `Sessions and the Selection survive a dead link and are replaced on reconnect`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SwitchableLink()
            val app = HeimdallAppState(link, backgroundScope)
            val before = app.sessions
            assertTrue(before.size >= 2)
            val selected = before[1].id
            app.select(selected)

            link.state.value = ConnectionState.Reconnecting(1)

            assertEquals(before, app.sessions, "the last known Sessions stay on screen")
            assertEquals(selected, app.selectionId, "the Selection does not move by itself")

            // Reconnect replaces the cache: one Session finished, one is new.
            val replacement = before.drop(1) + before[0].copy(id = "new-session", title = "New work")
            link.rows = replacement
            link.state.value = ConnectionState.Connected

            assertEquals(replacement, app.sessions)
            assertEquals(selected, app.selectionId, "a Session that is still there keeps the Selection")
        }

    @Test
    fun `a Selection whose Session is gone falls back to the first row`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SwitchableLink()
            val app = HeimdallAppState(link, backgroundScope)
            val gone = app.sessions[1].id
            app.select(gone)

            link.rows = listOf(app.sessions[0])
            link.state.value = ConnectionState.Reconnecting(1)
            link.state.value = ConnectionState.Connected

            assertEquals(app.sessions[0].id, app.selectionId)
        }

    @Test
    fun `the focused Transcript is re-read on reconnect`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SwitchableLink()
            val app = HeimdallAppState(link, backgroundScope)
            app.openFocus()
            assertEquals(Screen.Focus, app.screen)
            val reads = link.transcriptsRead
            assertTrue(reads > 0)

            link.state.value = ConnectionState.Reconnecting(1)
            link.state.value = ConnectionState.Connected

            assertTrue(link.transcriptsRead > reads, "the Transcript on screen is re-read")
            assertEquals(Screen.Focus, app.screen, "the user stays where they were")
        }

    @Test
    fun `a Prompt sent while the link is down is refused, not queued`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SwitchableLink()
            val app = HeimdallAppState(link, backgroundScope)
            val id = app.selectionId!!
            link.state.value = ConnectionState.Reconnecting(2)

            app.compose(true)
            assertFalse(app.composing, "Composing does not open while the link is down")

            app.draft = "carry on"
            app.sendPrompt()

            val refusal = app.refusals[id]
            assertEquals(Refusal.Call.Prompt, refusal?.call)
            assertEquals("Reconnecting — press again when the link is back", refusal?.reason)
            assertTrue(
                app.transcripts.values
                    .flatten()
                    .none { it.content == "carry on" },
                "nothing was sent",
            )
        }

    @Test
    fun `Allow, Deny and Interrupt are refused while the link is down`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SwitchableLink()
            val app = HeimdallAppState(link, backgroundScope)
            val waiting = app.sessions.first { it.isWaitingOnApproval() }
            app.select(waiting.id)
            link.state.value = ConnectionState.Reconnecting(1)

            app.answerApproval(approve = true)

            assertEquals(Refusal.Call.Approval, app.refusals[waiting.id]?.call)
            assertEquals(SessionStatus.Waiting, app.selection()!!.status, "the Approval is still waiting")

            val working = app.sessions.first { it.status == SessionStatus.Working }
            app.select(working.id)
            app.interrupt()
            assertEquals(Refusal.Call.Interrupt, app.refusals[working.id]?.call)
        }

    @Test
    fun `Try now asks the link to dial`() =
        runTest(UnconfinedTestDispatcher()) {
            val link = SwitchableLink()
            val app = HeimdallAppState(link, backgroundScope)

            app.tryNow()

            assertEquals(1, link.tryNowCalls)
        }

    /**
     * The real gateway with its link state under the test's thumb: only the listing,
     * the Transcript count and the link story differ from [FakeGateway].
     */
    private class SwitchableLink(
        private val fake: FakeGateway = FakeGateway(now = { CURRENT_TIME }),
    ) : HermesGateway by fake {
        val state = MutableStateFlow<ConnectionState>(ConnectionState.Connected)

        override val connection: StateFlow<ConnectionState> = state

        /** When set, the next listing returns these rows instead of the mock cast. */
        var rows: List<Session>? = null

        var transcriptsRead = 0
        var tryNowCalls = 0

        override suspend fun listStoredSessions(): List<Session> = rows ?: fake.listStoredSessions()

        override suspend fun getTranscript(sessionId: String): TranscriptResult {
            transcriptsRead++
            return fake.getTranscript(sessionId)
        }

        override fun tryNow() {
            tryNowCalls++
        }
    }

    private companion object {
        /** A fixed clock, so the mock cast is the same on every run. */
        const val CURRENT_TIME = 1_000_000L
    }
}
