plugins {
    alias(libs.plugins.kotlin.jvm)
}

// :core is the domain model: pure Kotlin, no Android, no I/O.
// Keeping it free of frameworks makes it fast to test and easy to read.

kotlin {
    jvmToolchain(17)
}

dependencies {
    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
}
