# Heimdall

> *The watchman of the gods sees across all nine realms. Yours watches your agents.*

Heimdall is an open-source companion app for the **AYN Thor** dual-screen
handheld. Lie on the couch and keep watch over your [Hermes](https://hermes-agent.nousresearch.com)
agent Sessions running on your PC: see what every agent is doing, step into any
Session, send Prompts and approve or deny commands, all from your hands.

- **Top screen:** the Dashboard of every Session (Subagents nested under their
  parents), or Focus Mode on one Session.
- **Bottom screen:** the Action Deck, actions for whatever you've selected.
- **Controls:** touch, D-pad, sticks and buttons, all rebindable.
- **Secure by default:** private over Tailscale, per-device access through
  **Bifrost**, every remote action audited. Heimdall never runs commands
  itself; Hermes does, after you approve them.

## Status

🌱 **Day zero.** We're charting the route to a v0.1 prototype on the
[wayfinder map](https://github.com/hazm8/heimdall/issues?q=label%3Awayfinder%3Amap).
The original product brief is in [`docs/brief/`](docs/brief/v0.1-decision-list.md).

## Find your way around

| Read | For |
|---|---|
| [`GLOSSARY.md`](GLOSSARY.md) | The words we use and what they mean |
| [`ARCHITECTURE.md`](ARCHITECTURE.md) | Where code lives and the rules it follows |
| [`docs/adr/`](docs/adr/) | Why things are the way they are |
| [`AGENTS.md`](AGENTS.md) | How to work here (for humans and AI agents alike) |
| [`CONTRIBUTING.md`](CONTRIBUTING.md) | How to send a change |

## Build

Requires JDK 17 and the Android SDK (API 34).

```bash
./gradlew check            # everything CI runs
./gradlew :app:installDebug
```

## License

[Apache-2.0](LICENSE)
