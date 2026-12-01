plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.serialization)
}

// :core is the domain model: pure Kotlin, no Android, no I/O.
// Keeping it free of frameworks makes it fast to test and easy to read.
// Serialization is a data format, not I/O: the app caches Sessions as JSON,
// and the annotations live with the types they describe.

kotlin {
    jvmToolchain(17)
}

dependencies {
    implementation(libs.kotlinx.serialization.json)

    testImplementation(platform(libs.junit.bom))
    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.launcher)
}

tasks.test {
    useJUnitPlatform()
}
