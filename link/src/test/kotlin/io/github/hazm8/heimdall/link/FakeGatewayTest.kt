package io.github.hazm8.heimdall.link

import io.github.hazm8.heimdall.core.SessionStatus
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNotNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class FakeGatewayTest : HermesGatewayContract() {
    override fun gateway(): HermesGateway = FakeGateway(now = { CURRENT_TIME })

    @Test
    fun `the mock link is always Connected`() =
        runTest {
            assertEquals(ConnectionState.Connected, gateway().connection.value)
        }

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
            val before = gateway.getTranscript(target.id).rows().size

            gateway.sendPrompt(target.id, "carry on with Heimdall")

            val transcript = gateway.getTranscript(target.id).rows()
            assertEquals(before + 1, transcript.size)
            assertEquals("carry on with Heimdall", transcript.last().content)
        }

    @Test
    fun `every Subagent's parent is in its own Project and precedes it`() =
        runTest {
            val stored = gateway().listStoredSessions()
            val byId = stored.associateBy { it.id }

            stored.filter { it.parentId != null }.forEach { subagent ->
                val parent = byId[subagent.parentId]
                assertNotNull(parent, "Subagent ${subagent.id} points at a missing parent")
                assertEquals(subagent.project, parent?.project, "a Subagent shares its parent's Project")
                assertTrue(
                    stored.indexOf(parent) < stored.indexOf(subagent),
                    "a parent is stored before its Subagent",
                )
            }
        }

    /**
     * The gateway's stored order is allowed to interleave Projects (statuses cycle
     * over blocks), so contiguity is not asserted here — it is the Dashboard
     * ordering's job, tested in :core as [dashboardOrder].
     */
    @Test
    fun `a Subagent sits directly after its own parent inside the parent's Project`() =
        runTest {
            val stored = gateway().listStoredSessions()

            val parentIndexes = stored.withIndex().filter { it.value.parentId == null }
            parentIndexes.forEachIndexed { position, (parentIndex, parent) ->
                val blockEnd = parentIndexes.getOrNull(position + 1)?.index ?: stored.size
                stored.subList(parentIndex + 1, blockEnd).forEach { row ->
                    if (row.project == parent.project) {
                        assertEquals(
                            parent.id,
                            row.parentId,
                            "'${row.title}' under '${parent.title}' must be its Subagent",
                        )
                    }
                }
            }
        }

    private companion object {
        /** A fixed clock: seeded timestamps must not depend on when the test runs. */
        const val CURRENT_TIME = 1_000_000L
    }
}
