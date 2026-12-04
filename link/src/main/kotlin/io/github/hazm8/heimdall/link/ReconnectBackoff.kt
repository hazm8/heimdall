package io.github.hazm8.heimdall.link

import kotlin.random.Random

/**
 * How long the connection waits before its next dial.
 *
 * The ladder is 1 s, 2 s, 4 s, 8 s, 16 s and then 30 s for every later attempt:
 * a PC that is switched off must not be hammered, and a Bifrost that comes back
 * is picked up within half a minute. Each wait is jittered by ±20 %, so two
 * Thors do not dial Bifrost in lockstep.
 *
 * The wait is measured from the end of a failed attempt, so the time Bifrost
 * spends minting an upstream ticket does not stack on top of it. A successful
 * dial resets the ladder.
 */
internal class ReconnectBackoff(
    /** The random source for the jitter, in -1.0..1.0. Tests pass a fixed one. */
    private val jitter: () -> Double = { Random.nextDouble(-1.0, 1.0) },
    /** The ladder, in milliseconds. Tests pass a short one so a retry is quick. */
    private val ladder: LongArray = DEFAULT_LADDER,
) {
    /** The wait before the given attempt, in milliseconds. Attempt 1 waits [ladder]'s first step. */
    fun delayMillis(attempt: Int): Long {
        val step = ladder[(attempt - 1).coerceIn(0, ladder.lastIndex)]
        return (step * (1.0 + JITTER * jitter())).toLong().coerceAtLeast(0L)
    }

    private companion object {
        /** The ladder, in milliseconds: doubling to a ceiling of 30 s. */
        val DEFAULT_LADDER = longArrayOf(1_000L, 2_000L, 4_000L, 8_000L, 16_000L, 30_000L)

        /** The jitter fraction: a wait is never more than a fifth off its step. */
        const val JITTER = 0.2
    }
}
