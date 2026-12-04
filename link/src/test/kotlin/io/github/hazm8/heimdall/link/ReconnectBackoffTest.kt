package io.github.hazm8.heimdall.link

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The reconnect ladder from issue #37: 1 s, 2 s, 4 s, 8 s, 16 s, 30 s and 30 s
 * after that, each wait jittered by ±20 %.
 */
class ReconnectBackoffTest {
    @Test
    fun `the ladder doubles to a ceiling and stays there`() {
        val backoff = ReconnectBackoff(jitter = { 0.0 })

        val waits = (1..8).map { backoff.delayMillis(it) }

        assertEquals(listOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L, 30_000L, 30_000L), waits)
    }

    @Test
    fun `a wait is never more than a fifth off its ladder step`() {
        val early = ReconnectBackoff(jitter = { -1.0 })
        val late = ReconnectBackoff(jitter = { 1.0 })

        (1..8).forEach { attempt ->
            val step = ReconnectBackoff(jitter = { 0.0 }).delayMillis(attempt)
            assertTrue(early.delayMillis(attempt) >= step * 0.8, "attempt $attempt waited too little")
            assertTrue(late.delayMillis(attempt) <= step * 1.2, "attempt $attempt waited too long")
        }
    }

    @Test
    fun `a wait is never negative`() {
        assertTrue(ReconnectBackoff(jitter = { -1.0 }).delayMillis(1) >= 0L)
    }
}
