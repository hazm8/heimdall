# Kotlin reference drafts (not compiled)

These `.kt.txt` files are the first pass at turning
[`HEIMDALL_DESIGN_SYSTEM.md`](../HEIMDALL_DESIGN_SYSTEM.md) into Compose code. They
are kept as design reference only, not built:

- They were written before the domain model existed, so they define their own
  `SessionStatus` and their own UI model types instead of using `:core`.
- They do not compile (for example a duplicated `containerColor` argument and a
  non-existent `Outline.Border`).

The real UI belongs in `:app`, reading `:core` types and `:link`'s `HermesGateway`.
Reuse the tokens and layout ideas here when the Dashboard lands; do not copy the
types. Nothing in this folder is on the Gradle source path, and `./gradlew check`
ignores it.
