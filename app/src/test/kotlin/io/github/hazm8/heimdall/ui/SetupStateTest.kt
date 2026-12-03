package io.github.hazm8.heimdall.ui

import io.github.hazm8.heimdall.link.Pairing
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

/**
 * The setup path without a Thor: the field, the Pair button and the request all ask
 * the Pairing Code rule, and this proves they agree.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class SetupStateTest {
    @Test
    fun `the Pair button waits for an address and a whole code`() =
        runTest(UnconfinedTestDispatcher()) {
            val setup = SetupState { _, _ -> Pairing.Refused("never asked") }

            assertFalse(setup.ready, "no address and no code")
            setup.address = "100.122.88.89:8790"
            assertFalse(setup.ready, "an address alone is not enough")
            setup.typeCode("8FYCUHHPQ")
            assertFalse(setup.ready, "nine characters is not a whole code")
            setup.typeCode("8FYCUHHPQW")
            assertTrue(setup.ready)
        }

    @Test
    fun `typing a code in lower case with a space gives the code that is sent`() =
        runTest(UnconfinedTestDispatcher()) {
            val asked = mutableListOf<Pair<String, String>>()
            val setup =
                SetupState { address, code ->
                    asked += address to code
                    Pairing.Paired(
                        endpoint = "ws://100.122.88.89:8790/ws",
                        token = "token",
                        name = "thor",
                        role = "operator",
                    )
                }
            setup.address = "100.122.88.89:8790"
            setup.typeCode(" 8fycu-hhpqw ")

            // What the field shows is what the button judges and what the request sends.
            assertEquals("8FYCUHHPQW", setup.code)
            assertTrue(setup.ready)

            var paired: Pairing.Paired? = null
            setup.pair(this) { paired = it }

            assertEquals(listOf("100.122.88.89:8790" to "8FYCUHHPQW"), asked)
            assertEquals("thor", paired?.name)
            assertFalse(setup.busy)
        }

    @Test
    fun `a refusal keeps Bifrost's sentence and the button comes back`() =
        runTest(UnconfinedTestDispatcher()) {
            val setup = SetupState { _, _ -> Pairing.Refused("wrong Pairing Code") }
            setup.address = "100.122.88.89:8790"
            setup.typeCode("8FYCUHHPQW")

            var paired: Pairing.Paired? = null
            setup.pair(this) { paired = it }

            assertNull(paired)
            assertEquals("wrong Pairing Code", setup.error)
            assertTrue(setup.ready, "the button is live again after a refusal")
        }

    @Test
    fun `an unfinished code never reaches Bifrost`() =
        runTest(UnconfinedTestDispatcher()) {
            var asked = 0
            val setup =
                SetupState { _, _ ->
                    asked++
                    Pairing.Refused("never asked")
                }
            setup.address = "100.122.88.89:8790"
            setup.typeCode("8FYCUHHPQ")

            setup.pair(this) { }

            assertEquals(0, asked)
            assertNull(setup.error)
        }
}
