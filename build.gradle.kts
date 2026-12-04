plugins {
    base
    alias(libs.plugins.android.application) apply false
    alias(libs.plugins.kotlin.android) apply false
    alias(libs.plugins.kotlin.jvm) apply false
    alias(libs.plugins.kotlin.compose) apply false
    alias(libs.plugins.detekt) apply false
    alias(libs.plugins.spotless)
}

// ---------------------------------------------------------------------------
// Formatting: one tool, whole repo. Run `./gradlew spotlessApply` to fix.
// ---------------------------------------------------------------------------
spotless {
    val ktlintVersion = libs.versions.ktlint.get()
    kotlin {
        target("**/*.kt")
        // Agent worktrees live inside the checkout; their files are another task's
        // in-flight work, not this tree's sources.
        targetExclude("**/build/**", "**/.worktrees/**")
        ktlint(ktlintVersion)
    }
    kotlinGradle {
        target("**/*.gradle.kts")
        targetExclude("**/build/**", "**/.worktrees/**")
        ktlint(ktlintVersion)
    }
}

// ---------------------------------------------------------------------------
// Static analysis: detekt on every module, same config, no baseline.
// ---------------------------------------------------------------------------
subprojects {
    apply(plugin = "io.gitlab.arturbosch.detekt")
    extensions.configure<io.gitlab.arturbosch.detekt.extensions.DetektExtension> {
        buildUponDefaultConfig = true
        config.setFrom(rootProject.file("config/detekt/detekt.yml"))
    }
}

// ---------------------------------------------------------------------------
// Architecture rules. The module graph is a design decision, so it is written
// down here and enforced. Adding a module or an edge means editing this map
// AND ARCHITECTURE.md, which forces the conversation to happen.
// ---------------------------------------------------------------------------
val allowedModuleDependencies: Map<String, Set<String>> =
    mapOf(
        ":core" to emptySet(),
        ":app" to setOf(":core", ":link"),
        ":link" to setOf(":core"),
    )

val checkArchitecture by tasks.registering {
    group = "verification"
    description = "Fails if a module is missing from ARCHITECTURE.md or depends on a module it may not."
    val codemap = rootProject.file("ARCHITECTURE.md")
    inputs.file(codemap)
    inputs.file(rootProject.file("settings.gradle.kts"))
    doLast {
        val codemapText = codemap.readText()
        val problems = mutableListOf<String>()
        subprojects.forEach { module ->
            if ("`${module.path}`" !in codemapText) {
                problems += "${module.path} has no entry in ARCHITECTURE.md"
            }
            val allowed = allowedModuleDependencies[module.path]
            if (allowed == null) {
                problems += "${module.path} is not declared in allowedModuleDependencies (build.gradle.kts)"
                return@forEach
            }
            module.configurations
                .flatMap { it.dependencies.withType(ProjectDependency::class.java) }
                .map { it.dependencyProject.path }
                .filter { it != module.path && it !in allowed }
                .distinct()
                .forEach { problems += "${module.path} may not depend on $it" }
        }
        if (problems.isNotEmpty()) {
            throw GradleException("Architecture check failed:\n  - " + problems.joinToString("\n  - "))
        }
    }
}

tasks.check { dependsOn(checkArchitecture) }
