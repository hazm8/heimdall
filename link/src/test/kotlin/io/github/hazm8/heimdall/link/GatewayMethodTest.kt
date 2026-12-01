package io.github.hazm8.heimdall.link

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import java.io.File

/**
 * The adapter may send only what Bifrost's allowlist knows (ADR-0003), and the pinned
 * contract is where that list lives. Renaming a method on one side alone fails here.
 */
class GatewayMethodTest {
    @Test
    fun `the methods the adapter sends are exactly the pinned contract's`() {
        val contract = Json.parseToJsonElement(File("protocol/gateway-contract.openrpc.json").readText()).jsonObject
        val pinned =
            contract
                .getValue("methods")
                .jsonArray
                .map {
                    it.jsonObject
                        .getValue("name")
                        .jsonPrimitive.content
                }.toSet()

        assertEquals(GatewayMethod.entries.map { it.wire }.toSet(), pinned)
    }
}
