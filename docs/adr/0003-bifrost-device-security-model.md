# Bifrost admits devices by pairing, role and method allowlist

Bifrost is the only way a Thor reaches Hermes ([ADR-0001](0001-speak-hermes-gateway-protocol-through-bifrost.md)). This records how it decides who gets in and what they may do. A stolen Thor is the main threat: it is pocketable and, through Hermes, can run commands on the PC.

## Decision

- **Network and token.** Bifrost listens only on the PC's Tailscale address, as plain `ws://` (WireGuard already encrypts). A device needs both Tailscale reachability and its own device token.
- **Pairing.** `bifrost pair --role <role> --name <name>` on the PC prints a Pairing Code: 10 characters from an alphabet without look-alikes, valid 5 minutes, single use, void after 3 wrong attempts. The Thor has no camera, so the user types it. Bifrost then issues a long random device token, stores only its hash, and Heimdall keeps the token in the Android Keystore. Pairing can only be started at the PC console.
- **Revocation.** `bifrost revoke <name>` deletes the hash and closes that device's sockets at once. Tokens do not expire. `bifrost devices` lists devices with last-seen time.
- **Roles.** **Viewer** may read (list Sessions, Transcripts, the live Subagent tree, pending Approvals, Projects). **Operator** may also send Prompts, steer, interrupt and answer Approvals. Each role is a list of `hermes-gateway-v1` method names; anything not listed is denied. The list lives in one file, `link/protocol/allowlist.json`, which names each method and the minimum Role it needs; Bifrost's table and the Thor's adapter are both generated from it, so the two cannot drift. v0.1 admits nine methods: `session.list`, `session.active_list`, `session.history` and `projects.tree` for Viewer, `session.resume`, `prompt.submit`, `session.interrupt`, `approval.respond` and `client.capabilities` for Operator. `projects.tree` is read-only and carries the Project each Session belongs to, so the Dashboard can group Sessions; nothing on it writes. `client.capabilities` is Operator because it says what the calling client can answer — including `desktop_local`, which starts a local desktop on the PC — and because Hermes delivers a raised Approval only to a client that has said it answers server→client requests. A Viewer that attached without it would make every Approval unanswerable, so attaching is an Operator act. Creating a Session is not on the list: `session.create` is denied to every Role, so a Thor cannot start a Session on the PC.
- **Parameter limits.** Bifrost refuses any call that carries `yolo`, `api_key`, `base_url`, `safe_mode`, `ignore_rules`, `toolsets`, `accept_hooks` or `client_env`, whatever method the call names: the ban is not tied to one method, so no call can dress a Session up to run without approval. `approval.respond` allows approve-once and deny, not "always approve".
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
- Method names in the role lists must be reviewed on each Hermes release, along with the generated models in `:link`. The list itself is one file, `link/protocol/allowlist.json`; a change to it regenerates Bifrost's table and the Thor's adapter, and the tests fail if either is out of step.
- Bifrost is a Go program inside this repo (`bifrost/`) that Gradle does not build, so its build and tests have their own CI step.
