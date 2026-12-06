# Architecture

This is the codemap: where things live and why. Read it before you change the
shape of the code. It describes the stable shape only. Details change too often
and belong in the code itself.

> **Keep this file true.** If you add, remove, rename or re-wire a module, update
> this file in the same change. `./gradlew check` fails if a module is missing
> from here or depends on a module it shouldn't (`checkArchitecture` in
> `build.gradle.kts`).

## The big picture

```
┌──────────── AYN Thor (Android) ────────────┐        ┌──────────── PC ────────────┐
│                                            │        │                            │
│  Heimdall                                  │  Tail- │  Bifrost ──► Hermes        │
│  ├─ top screen:    Dashboard / Focus Mode  │◄─scale─►  (proxy)     /api/ws       │
│  └─ bottom screen: Action Deck             │   WS   │  auth+audit  hermes-       │
│                                            │        │              gateway-v1    │
└────────────────────────────────────────────┘        └────────────────────────────┘
```

Heimdall never runs commands itself. It asks Hermes to, through Bifrost, and
Hermes keeps its own approval system. See
[ADR-0001](docs/adr/0001-speak-hermes-gateway-protocol-through-bifrost.md).

## Modules

Few modules, each deep. A new module needs a real reason, usually a seam with
two adapters. See [ADR-0002](docs/adr/0002-few-deep-modules.md).

| Module | What it is | May depend on | Start reading at |
|---|---|---|---|
| `:core` | The domain model: Sessions, Transcripts, Approvals, Bindings and the rules about them. Pure Kotlin, no Android, no I/O. | nothing | `SessionStatus.kt`, `Session.kt`, `AgentMessage.kt`, `Approval.kt`, `Screen.kt`, `Context.kt`, `ControlProfile.kt` |
| `:link` | The connection to Hermes. `HermesGateway` is what the UI needs; the Fake and Bifrost adapters implement it. | `:core` | `HermesGateway.kt`, `FakeGateway.kt` |
| `:app` | The Android app: Compose UI for both screens, navigation and input handling. | `:core`, `:link` | `MainActivity.kt` |

### Adapters and the contract

`:link` holds one interface and the adapters behind it. `FakeGateway` serves the
v0.1 mock data; `BifrostConnection` speaks `hermes-gateway-v1` over the WebSocket
Bifrost serves, with its wire models generated from the pinned contract in
`link/protocol`. Both must pass `HermesGatewayContract` in `link/src/test`, so a
change that only one adapter supports fails the build instead of surfacing as a UI
bug.

`BifrostConnection` owns the socket: it replaces a dead or silent one behind the
same interface (a close, a failed send or a call that never comes back all discard
it; then backoff, then a fresh dial with the stored endpoint and token) and reports
the link through `HermesGateway.connection`, so the screens never guess from a failed
call whether Bifrost is there.

### Outside Gradle

- `bifrost/`: the PC-side proxy, Go, built and tested with `go build` / `go test` (see
  `bifrost/README.md`). It admits a Thor by token, applies ADR-0003's Role allowlist and
  audit, and passes frames through to Hermes's own `/api/ws`. Nothing in `:app` or `:link`
  knows it exists: to Heimdall it is just a WebSocket with a bearer token. Its method
  table is generated from `link/protocol/allowlist.json`, the same file the Thor's
  adapter is generated from, so the two halves cannot name different methods. On Windows
  the same binary also owns the notification-area mark and its WebView2 pop-up
  ([ADR-0005](docs/adr/0005-bifrost-tray-and-webview2.md)); the state mapping and the
  pairing client are ordinary Go, and only the systray/Win32 shell is `_windows.go`.

### Allowed Module Dependencies

The graph below is enforced by `./gradlew check` (`allowedModuleDependencies` in
`build.gradle.kts`). Breaking a rule is a design change, not a refactor.

```
:core   → nothing
:link   → :core
:app    → :core, :link
```

This keeps `:core` free of Android, network, or storage, and prevents drift.

## Invariants

Rules the code relies on. Breaking one is a design change, not a refactor.

- `:core` has no Android, network or storage dependencies.
- Session overview data and the live Transcript stream are separate. The
  Dashboard never needs a Transcript.
- Heimdall never executes shell commands, and holds no PC credentials beyond its
  own device token.
- Sessions live on the PC. Heimdall caches them but never owns them.

## Where things go

| You want to… | Put it in |
|---|---|
| Add a domain rule (e.g. when a Session demands Attention) | `:core` |
| Add a screen, panel or control binding | `:app` |
| Talk to Hermes | `:link` (once it exists) |
| Record a hard-to-reverse decision | `docs/adr/` |
| Define a word | `GLOSSARY.md` |
