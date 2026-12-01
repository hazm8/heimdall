package io.github.hazm8.heimdall.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.assertThrows

class SessionStatusTest {
    @Test
    fun `only Waiting and Error demand attention on their own`() {
        val demanding = SessionStatus.entries.filter { it.demandsAttention }

        assertEquals(listOf(SessionStatus.Waiting, SessionStatus.Error), demanding)
    }

    @Test
    fun `Done and Error are the only statuses that are not live`() {
        val notLive = SessionStatus.entries.filterNot { it.isLive }

        assertEquals(listOf(SessionStatus.Done, SessionStatus.Error), notLive)
    }

    @Test
    fun `changing status recomputes Attention`() {
        val session = session(status = SessionStatus.Working)

        assertFalse(session.withStatus(SessionStatus.Working).demandsAttention)
        assertTrue(session.withStatus(SessionStatus.Waiting).demandsAttention)
        assertTrue(session.withStatus(SessionStatus.Error).demandsAttention)
    }

    @Test
    fun `a Session whose Attention disagrees with its status is rejected`() {
        assertThrows<IllegalArgumentException> {
            session(status = SessionStatus.Idle, demandsAttention = true)
        }
    }

    private fun session(
        status: SessionStatus,
        demandsAttention: Boolean = status.demandsAttention,
    ) = Session(
        id = "session-1",
        title = "Session",
        status = status,
        demandsAttention = demandsAttention,
    )
}
