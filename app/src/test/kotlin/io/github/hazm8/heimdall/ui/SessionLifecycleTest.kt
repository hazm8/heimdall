package io.github.hazm8.heimdall.ui

import io.github.hazm8.heimdall.core.AgentMessage
import io.github.hazm8.heimdall.core.PendingApproval
import io.github.hazm8.heimdall.core.Screen
import io.github.hazm8.heimdall.core.SessionStatus
import io.github.hazm8.heimdall.link.ApprovalResult
import io.github.hazm8.heimdall.link.FakeGateway
import io.github.hazm8.heimdall.link.HermesGateway
import io.github.hazm8.heimdall.link.PromptResult
import io.github.hazm8.heimdall.link.TranscriptResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * One scripted walk of the v0.1 prototype: the same [HeimdallAppState] both screens
 * use, driven against the seeded [FakeGateway]. No Thor needed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SessionLifecycleTest {
    @Test
    fun `walk from Dashboard through an Approval and a Prompt and back`() =
        runTest(UnconfinedTestDispatcher()) {
            val state = HeimdallAppState(FakeGateway(now = { 1_000L }), backgroundScope)

            // Dashboard lists the seeded Sessions, Selection starts on the first row.
            assertEquals(Screen.Dashboard, state.screen)
            assertTrue(state.sessions.isNotEmpty())
            assertEquals(state.sessions.size, state.dashboardSessions().size)
            assertNotNull(state.selection())
            assertTrue(state.attentionCount > 0)

            // Select a Waiting Session with an Approval.
            repeat(state.sessions.size) {
                if (state.selection()?.isWaitingOnApproval() != true) state.nextAttention()
            }
            val waiting = state.selection()!!
            assertEquals(SessionStatus.Waiting, waiting.status)
            assertNotNull(waiting.pendingApproval)
            val attentionBefore = state.attentionCount

            // Open it in Focus Mode: the Transcript loads, the Selection is unchanged.
            state.openFocus()
            assertEquals(Screen.Focus, state.screen)
            assertEquals(waiting.id, state.selectionId)
            assertTrue(state.transcripts.getValue(waiting.id).isNotEmpty())

            // Answer the Approval from the Action Deck: Waiting clears.
            state.answerApproval(approve = true)
            val approved = state.selection()!!
            assertEquals(SessionStatus.Working, approved.status)
            assertNull(approved.pendingApproval)
            assertEquals(attentionBefore - 1, state.attentionCount)

            // A Prompt is sent only once typed and Send pressed: it lands in the Transcript.
            state.compose(true)
            state.draft = "carry on"
            state.sendPrompt()
            val last = state.transcripts.getValue(waiting.id).last()
            assertEquals(AgentMessage.AgentRole.User, last.role)
            assertEquals("carry on", last.content)

            // Back to the Dashboard: the Selection survives the round trip.
            state.back()
            assertEquals(Screen.Dashboard, state.screen)
            assertEquals(waiting.id, state.selectionId)
        }

    @Test
    fun `a refused Prompt is shown on its Session and cleared by the next success`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            var refuse = true
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun sendPrompt(
                            sessionId: String,
                            prompt: String,
                        ): PromptResult =
                            if (refuse) {
                                PromptResult(
                                    success = false,
                                    error = "forbidden",
                                )
                            } else {
                                fake.sendPrompt(sessionId, prompt)
                            }
                    },
                    backgroundScope,
                )
            val id = state.selection()!!.id

            state.compose(true)
            state.draft = "carry on"
            state.sendPrompt()

            // The note names the call and repeats the PC's reason word for word.
            val refusal = state.refusals[id]
            assertNotNull(refusal)
            assertEquals(Refusal.Call.Prompt, refusal?.call)
            assertEquals("forbidden", refusal?.reason)
            // A refused Prompt never lands in the Transcript: nothing was sent.
            assertTrue(state.transcripts.getValue(id).none { it.content == "carry on" })

            // The Session's next successful call clears it.
            refuse = false
            state.compose(true)
            state.draft = "carry on"
            state.sendPrompt()
            assertNull(state.refusals[id])
        }

    @Test
    fun `a refused Approval is shown on its Session`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun answerApproval(
                            sessionId: String,
                            approval: PendingApproval,
                            approve: Boolean,
                        ): ApprovalResult = ApprovalResult(success = false, error = "not_found")
                    },
                    backgroundScope,
                )
            repeat(state.sessions.size) {
                if (state.selection()?.isWaitingOnApproval() != true) state.nextAttention()
            }
            val waiting = state.selection()!!

            state.answerApproval(approve = true)

            assertEquals(Refusal.Call.Approval, state.refusals[waiting.id]?.call)
            assertEquals("not_found", state.refusals[waiting.id]?.reason)
            assertEquals(SessionStatus.Waiting, state.selection()!!.status)
        }

    @Test
    fun `answering an Approval refreshes its Transcript once, after the answer is acknowledged`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            val acknowledged = CompletableDeferred<Unit>()
            var fetches = 0
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun answerApproval(
                            sessionId: String,
                            approval: PendingApproval,
                            approve: Boolean,
                        ): ApprovalResult {
                            acknowledged.await()
                            return fake.answerApproval(sessionId, approval, approve)
                        }

                        override suspend fun getTranscript(sessionId: String): TranscriptResult {
                            fetches++
                            return fake.getTranscript(sessionId)
                        }
                    },
                    backgroundScope,
                )
            repeat(state.sessions.size) {
                if (state.selection()?.isWaitingOnApproval() != true) state.nextAttention()
            }
            val waiting = state.selection()!!
            assertTrue(waiting.isWaitingOnApproval())
            state.openFocus()
            fetches = 0

            state.answerApproval(approve = true)
            testScheduler.runCurrent()
            assertEquals(0, fetches)

            acknowledged.complete(Unit)
            testScheduler.runCurrent()
            assertEquals(1, fetches)
        }

    @Test
    fun `a Prompt to a Session the PC no longer knows says so`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun sendPrompt(
                            sessionId: String,
                            prompt: String,
                        ): PromptResult = PromptResult(success = false, error = "Unknown Session: $sessionId")
                    },
                    backgroundScope,
                )
            val id = state.selection()!!.id

            state.draft = "carry on"
            state.sendPrompt()

            assertEquals("Unknown Session: $id", state.refusals[id]?.reason)
        }

    @Test
    fun `the triggers step the Selection one Project at a time and wrap`() =
        runTest(UnconfinedTestDispatcher()) {
            val state = HeimdallAppState(FakeGateway(now = { 1_000L }), backgroundScope)
            val rows = state.dashboardSessions()
            val starts = rows.indices.filter { it == 0 || rows[it - 1].project != rows[it].project }
            assertTrue(starts.size > 2)

            state.select(rows[starts[1]].id)
            state.moveProject(1)
            assertEquals(rows[starts[2]].id, state.selectionId)

            // Stepping back lands on the previous Project's first row, not its last.
            state.moveProject(-1)
            assertEquals(rows[starts[1]].id, state.selectionId)
            state.moveProject(-1)
            assertEquals(rows[starts[0]].id, state.selectionId)

            // Past the last Project comes the first one.
            state.select(rows[starts.last()].id)
            state.moveProject(1)
            assertEquals(rows[starts[0]].id, state.selectionId)
        }

    @Test
    fun `Composing sends nothing until Send, and Cancel throws the draft away`() =
        runTest(UnconfinedTestDispatcher()) {
            val state = HeimdallAppState(FakeGateway(now = { 1_000L }), backgroundScope)
            val id = state.selection()!!.id
            state.openFocus()
            val before = state.transcripts.getValue(id)

            // An empty draft sends nothing, and leaves Composing open.
            state.compose(true)
            assertTrue(state.composing)
            state.sendPrompt()
            assertEquals(before, state.transcripts.getValue(id))
            assertTrue(state.composing)

            // Send sends the typed draft, then leaves Composing with an empty draft.
            state.draft = "review the PR"
            state.sendPrompt()
            assertFalse(state.composing)
            assertEquals("", state.draft)
            val last = state.transcripts.getValue(id).last()
            assertEquals(AgentMessage.AgentRole.User, last.role)
            assertEquals("review the PR", last.content)

            // Cancel discards the draft and sends nothing.
            val afterSend = state.transcripts.getValue(id)
            state.compose(true)
            state.draft = "not this"
            state.compose(false)
            assertFalse(state.composing)
            assertEquals("", state.draft)
            assertEquals(afterSend, state.transcripts.getValue(id))
        }

    @Test
    fun `a rested Selection is prefetched, and a flick fires no fetches`() =
        runTest(UnconfinedTestDispatcher()) {
            val state = HeimdallAppState(FakeGateway(now = { 1_000L }), backgroundScope)
            val first = state.selectionId!!
            val second = state.dashboardSessions().last().id
            assertFalse(second in state.transcripts)

            // A movement waits out the debounce before fetching.
            state.select(second)
            testScheduler.advanceTimeBy(PREFETCH_DEBOUNCE_MS - 1)
            assertFalse(second in state.transcripts)
            testScheduler.advanceTimeBy(1)
            testScheduler.runCurrent()
            assertTrue(second in state.transcripts)

            // Flicking through rows restarts the wait, so only the last row is fetched.
            val third = state.dashboardSessions().first { it.id !in listOf(first, second) }.id
            state.select(third)
            testScheduler.advanceTimeBy(PREFETCH_DEBOUNCE_MS - 1)
            state.select(second)
            testScheduler.advanceTimeBy(PREFETCH_DEBOUNCE_MS)
            testScheduler.runCurrent()
            assertTrue(third !in state.transcripts)
        }

    @Test
    fun `opening Focus on a cached Transcript shows it and clears nothing`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            // The first fetch fills the cache; the second hangs until the test says so,
            // to catch the window where a refresh is in flight.
            val refresh = CompletableDeferred<Unit>()
            var fetches = 0
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun getTranscript(sessionId: String): TranscriptResult {
                            if (fetches++ > 0) refresh.await()
                            return fake.getTranscript(sessionId)
                        }
                    },
                    backgroundScope,
                )
            val id = state.selection()!!.id
            state.openFocus()
            assertTrue(state.transcripts.getValue(id).isNotEmpty())

            // Re-opening while the refresh is in flight keeps the cached rows showing.
            state.openFocus()
            assertTrue(state.transcripts.getValue(id).isNotEmpty())
            refresh.complete(Unit)
            testScheduler.runCurrent()
            assertTrue(state.transcripts.getValue(id).isNotEmpty())
        }

    @Test
    fun `a write to a Session refreshes its cached Transcript once, after the write is acknowledged`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            val acknowledged = CompletableDeferred<Unit>()
            var fetches = 0
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        // The gateway persists the user turn before it answers prompt.submit,
                        // so the row exists exactly when the write is acknowledged.
                        override suspend fun sendPrompt(
                            sessionId: String,
                            prompt: String,
                        ): PromptResult {
                            acknowledged.await()
                            return fake.sendPrompt(sessionId, prompt)
                        }

                        override suspend fun getTranscript(sessionId: String): TranscriptResult {
                            fetches++
                            return fake.getTranscript(sessionId)
                        }
                    },
                    backgroundScope,
                )
            val id = state.selection()!!.id
            state.openFocus()
            fetches = 0 // Focus's own read, not the write's.

            state.compose(true)
            state.draft = "carry on"
            state.sendPrompt()
            testScheduler.runCurrent()

            // Nothing is re-read before the PC acknowledges the write...
            assertEquals(0, fetches)
            assertTrue(state.transcripts.getValue(id).none { it.content == "carry on" })

            // ...and the one read that follows carries it.
            acknowledged.complete(Unit)
            testScheduler.runCurrent()
            assertEquals(1, fetches)
            assertEquals(
                "carry on",
                state.transcripts
                    .getValue(id)
                    .last()
                    .content,
            )
        }

    @Test
    fun `the landing index is the newest message plus the Approval row`() {
        // A long Transcript lands on its last message with no Approval pending.
        assertEquals(119, transcriptLastIndex(119, waitingOnApproval = false))
        // The Approval card is one row past the newest message when it renders.
        assertEquals(120, transcriptLastIndex(119, waitingOnApproval = true))
        // Nothing yet loaded: nothing to land on.
        assertEquals(0, transcriptLastIndex(0, waitingOnApproval = false))
    }

    @Test
    fun `a refreshed Transcript follows new rows only while the view is at the bottom`() {
        // First arrival always lands on the newest row, Approval row or not.
        assertEquals(119, transcriptFollowIndex(landed = false, following = false, lastIndex = 120))
        assertEquals(119, transcriptFollowIndex(landed = false, following = true, lastIndex = 120))

        // Following the live Session: each append moves to the new newest row.
        assertEquals(124, transcriptFollowIndex(landed = true, following = true, lastIndex = 125))

        // Reading back: a row arriving must not yank the view to the bottom.
        assertNull(transcriptFollowIndex(landed = true, following = false, lastIndex = 125))

        // Nothing to land on yet.
        assertNull(transcriptFollowIndex(landed = false, following = true, lastIndex = 0))
    }

    @Test
    fun `a failed Transcript read is shown as a failure, never as an empty Session`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            var refuse = true
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun getTranscript(sessionId: String): TranscriptResult =
                            if (refuse) {
                                TranscriptResult.Failed("Bifrost is not answering")
                            } else {
                                fake.getTranscript(sessionId)
                            }
                    },
                    backgroundScope,
                )
            val id = state.selectionId!!
            state.openFocus()

            // The PC's own reason reaches the screen; the read is not cached as "no messages".
            assertEquals("Bifrost is not answering", state.transcriptFailures[id])
            assertFalse(id in state.transcripts, "a failed read must not be cached as an empty Transcript")

            // The next successful read clears the failure and shows the real rows.
            refuse = false
            state.openFocus()

            assertNull(state.transcriptFailures[id])
            assertTrue(state.transcripts.getValue(id).isNotEmpty())
        }

    @Test
    fun `an empty Transcript is a real answer, not a failed read`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun getTranscript(sessionId: String): TranscriptResult =
                            TranscriptResult.Read(emptyList())
                    },
                    backgroundScope,
                )
            val id = state.selectionId!!
            state.openFocus()

            assertEquals(emptyList<AgentMessage>(), state.transcripts.getValue(id))
            assertTrue(state.transcriptFailures.isEmpty(), "an empty Session is not a failed read")
        }

    @Test
    fun `a failed refresh keeps the last good Transcript`() =
        runTest(UnconfinedTestDispatcher()) {
            val fake = FakeGateway(now = { 1_000L })
            var refuse = false
            val state =
                HeimdallAppState(
                    object : HermesGateway by fake {
                        override suspend fun getTranscript(sessionId: String): TranscriptResult =
                            if (refuse) {
                                TranscriptResult.Failed("Bifrost is not answering")
                            } else {
                                fake.getTranscript(sessionId)
                            }
                    },
                    backgroundScope,
                )
            val id = state.selectionId!!
            state.openFocus()
            val rows = state.transcripts.getValue(id)

            refuse = true
            state.openFocus()

            assertEquals(rows, state.transcripts.getValue(id), "stale rows stay readable")
            assertEquals("Bifrost is not answering", state.transcriptFailures[id])
        }

    @Test
    fun `the FocusTiming line tells a failed read from an empty one`() {
        assertEquals(
            "session.history 0 rows in 7 ms",
            transcriptTimingLine(TranscriptResult.Read(emptyList()), 7),
        )
        assertEquals(
            "session.history failed in 2 ms: Bifrost is not answering",
            transcriptTimingLine(TranscriptResult.Failed("Bifrost is not answering"), 2),
        )
    }
}
