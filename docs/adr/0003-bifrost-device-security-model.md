# Bifrost admits devices by pairing, role and method allowlist

Bifrost is the only way a Thor reaches Hermes ([ADR-0001](0001-speak-hermes-gateway-protocol-through-bifrost.md)). This records how it decides who gets in and what they may do. A stolen Thor is the main threat: it is pocketable and, through Hermes, can run commands on the PC.

## Decision

- **Network and token.** Bifrost listens only on the PC's Tailscale address, as plain `ws://` (WireGuard already encrypts). A device needs both Tailscale reachability and its own device token.
- **Pairing.** `bifrost pair --role <role> --name <name>` on the PC prints a Pairing Code: 10 characters from an alphabet without look-alikes, valid 5 minutes, single use, void after 3 wrong attempts. The Thor has no camera, so the user types it. Bifrost then issues a long random device token, stores only its hash, and Heimdall keeps the token in the Android Keystore. Pairing can only be started at the PC console.
- **Revocation.** `bifrost revoke <name>` deletes the hash and closes that device's sockets at once. Tokens do not expire. `bifrost devices` lists devices with last-seen time.
- **Roles.** **Viewer** may read (list Sessions, Transcripts, the live Subagent tree, pending Approvals, Projects). **Operator** may also send Prompts, steer, interrupt, answer Approvals and create Sessions. Each role is a list of `hermes-gateway-v1` method names; anything not listed is denied.
- **Parameter limits.** For `session.create`, Bifrost passes only `title`, `cwd` or Project, `model`, `skills` and `source`, and refuses requests that include `yolo`, `api_key`, `base_url`, `safe_mode`, `ignore_rules`, `toolsets`, `accept_hooks` or `client_env`. `approval.respond` allows approve-once and deny, not "always approve".
- **Upstream auth.** For each upstream dial Bifrost mints a one-use ticket with `hermes gateway attach --json` (it expires after 30 seconds) and dials loopback `/api/ws`. This is the only command Bifrost runs, it takes no input from a device, and it lives in one function so a future Hermes minting API replaces just that. When Hermes restarts or its `authority_epoch` changes, Bifrost closes the device socket and Heimdall reconnects.
- **Two sockets.** Hermes handles calls on one socket serially, so Heimdall opens a `control` and a `bulk` socket (Transcript reads) per device, each with its own upstream socket. Bifrost does no multiplexing.
- **Audit.** One JSON line per event in a local append-only file, rotated by size: time, device, role, socket, method, allowed or denied, outcome, Session ID. Prompt text is recorded only as length and hash. Transcript content and tokens are never recorded. Pairing, revocation and connect/disconnect are logged too.
- **Stored Subagent parentage.** Bifrost never reads Hermes's `state.db`. v0.1 shows the live tree only.
- **Language.** Go: one static binary, same on Windows and Debian, no runtime to install.

## Considered options

- **Hold the dashboard session token** instead of minting tickets: rejected. It is a long-lived master key sitting in Bifrost's config.
- **QR-code pairing**: rejected, the Thor has no camera.
- **Token expiry**: rejected for v0.1. Re-pairing a handheld on a schedule costs more than it protects; manual revoke covers a lost device.
- **Python or Kotlin for Bifrost**: rejected. Python needs an environment on each host; Kotlin needs a JVM for a thin proxy.
- **Reading `state.db` for historical Subagent parentage**: rejected. It couples Bifrost to Hermes's private schema.

## Consequences

- Bifrost depends on the output format of `hermes gateway attach --json`. Pin it with a test against a real gateway.
- Method names in the role lists must be reviewed on each Hermes release, along with the generated models in `:link`.
- Bifrost is a Go program inside this repo (`bifrost/`) that Gradle does not build, so its build and tests need their own CI step.
