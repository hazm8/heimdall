plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// :link is the connection to Hermes: one interface, two adapters.
// Fake serves v0.1; Bifrost is the real WebSocket client behind the same seam.
// Nothing here may reach into Hermes internals: see ADR-0001.

// The wire models are generated from the pinned hermes-gateway-v1 contract, so they can
// never be hand-edited: `python3 link/protocol/generate.py` re-pins the contract from
// Hermes, and every build regenerates the Kotlin from it. The adapter's method enum
// comes from the one allowlist (protocol/allowlist.json) that also generates Bifrost's
// table, so the Thor and the proxy cannot name different methods. See protocol/README.md.
val generateProtocol by tasks.registering(Exec::class) {
    group = "build"
    description = "Generate the hermes-gateway-v1 models into build/generated/protocol."
    val contract = file("protocol/gateway-contract.openrpc.json")
    val allowlist = file("protocol/allowlist.json")
    val output =
        layout.buildDirectory.file(
            "generated/protocol/kotlin/io/github/hazm8/heimdall/link/protocol/GatewayContract.kt",
        )
    val methodOutput =
        layout.buildDirectory.file(
            "generated/protocol/kotlin/io/github/hazm8/heimdall/link/GatewayMethod.kt",
        )
    inputs.file(contract)
    inputs.file(allowlist)
    inputs.file(file("protocol/generate.py"))
    outputs.file(output)
    outputs.file(methodOutput)
    commandLine(
        "python3",
        "protocol/generate.py",
        "--out",
        output.get().asFile.absolutePath,
        "--method-out",
        methodOutput.get().asFile.absolutePath,
    )
}

kotlin {
    jvmToolchain(17)
    // The provider carries the generateProtocol dependency into compileKotlin.
    sourceSets["main"].kotlin.srcDir(generateProtocol.map { layout.buildDirectory.dir("generated/protocol/kotlin") })
}

dependencies {
    // The interface speaks in domain terms (Session, AgentMessage), so :core leaks
    // into every caller's compile classpath by design.
    api(project(":core"))

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.mockwebserver)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
    dependsOn(generateProtocol)
}
