# Few deep modules, not many thin ones

Android projects often split into dozens of small Gradle modules (`:feature:x:ui`, `:feature:x:domain`, `:core:common`…). We deliberately don't. Each module adds interface surface, build configuration and things to learn, and most of those splits are shallow: they pass data through without hiding anything. For an open-source project that newcomers and AI agents need to navigate, fewer and deeper modules give more understanding per file read.

A new module is justified only when it hides real complexity behind a small interface **and** something actually varies across it (a seam with two adapters), or when a hard dependency rule needs enforcing (for example, `:core` must stay free of Android). The allowed module graph lives in `build.gradle.kts` (`allowedModuleDependencies`) and in `ARCHITECTURE.md`, and `./gradlew check` enforces both.
