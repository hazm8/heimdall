plugins {
    alias(libs.plugins.kotlin.jvm)
}

// :link is the connection to Hermes: one interface, two adapters.
// Fake serves v0.1; Bifrost is the real WebSocket client behind the same seam.
// Nothing here may reach into Hermes internals: see ADR-0001.

kotlin {
    jvmToolchain(17)
}

dependencies {
    // The interface speaks in domain terms (Session, AgentMessage), so :core leaks
    // into every caller's compile classpath by design.
    api(project(":core"))

    implementation(libs.kotlinx.coroutines.core)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testImplementation(libs.kotlinx.coroutines.test)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
}
