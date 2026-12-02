package io.github.hazm8.heimdall

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

/** The deadzone the stick and the D-pad hat share: one push is one step, centre is none. */
class StickAxisTest {
    @Test
    fun `past the deadzone counts, inside it does not, and the edge is still centre`() {
        assertEquals(1, axisDirection(0.9f))
        assertEquals(-1, axisDirection(-0.9f))
        assertEquals(0, axisDirection(0.5f))
        assertEquals(0, axisDirection(-0.5f))
        assertEquals(0, axisDirection(0.6f))
        assertEquals(0, axisDirection(0f))
    }
}
