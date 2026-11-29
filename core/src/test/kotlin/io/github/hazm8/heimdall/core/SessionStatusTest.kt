package io.github.hazm8.heimdall.core

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class SessionStatusTest {
    @Test
    fun `only Waiting and Error demand attention on their own`() {
        val demanding = SessionStatus.entries.filter { it.demandsAttention }

        assertEquals(listOf(SessionStatus.Waiting, SessionStatus.Error), demanding)
    }
}
