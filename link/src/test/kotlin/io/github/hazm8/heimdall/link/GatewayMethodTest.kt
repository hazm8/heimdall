package io.github.hazm8.heimdall.link

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The one allowlist: `protocol/allowlist.json`. The adapter's method enum and Bifrost's
 * table are both generated from it, and the pinned contract must name the same methods.
 * Renaming a method on one side alone fails here.
 */
class GatewayMethodTest {
    @Test
    fun `the methods the adapter sends are exactly the pinned contract's`() {
        assertEquals(contractMethods(), GatewayMethod.entries.map { it.wire }.toSet())
    }

    @Test
    fun `the pinned contract names exactly the allowlist's methods`() {
        assertEquals(allowlistMethods(), contractMethods())
    }

    private fun contractMethods(): Set<String> {
        val contract = Json.parseToJsonElement(File("protocol/gateway-contract.openrpc.json").readText()).jsonObject
        return contract
            .getValue("methods")
            .jsonArray
            .map {
                it.jsonObject
                    .getValue("name")
                    .jsonPrimitive.content
            }.toSet()
    }

    private fun allowlistMethods(): Set<String> {
        val allowlist = Json.parseToJsonElement(File("protocol/allowlist.json").readText()).jsonObject
        return allowlist.keys
    }
}
