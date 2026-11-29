# Heimdall ↔ Hermes: which existing interface can a remote Android client use?

Research date: 2026-11-29. Installed Hermes **0.23.4** (commit 8fc0374, `M:/Hermes/hermes-agent/install-stamp.json`).
HERMES_HOME `M:/hermes`. Read-only investigation; nothing in the install was changed.

## TL;DR

The surface Heimdall needs **already exists**: the profile gateway owner's **`/api/ws` WebSocket speaking
the `hermes-gateway-v1` JSON-RPC protocol**. The Desktop app, Ink TUI and dashboard chat all use it. It is
already served on this machine by the running `hermes gateway run` (PID in `M:/hermes/gateway_state.json`)
on the Webapp listener, `127.0.0.1:9120` (`webapp.enabled: true` in `M:/hermes/config.yaml`; live
`GET http://127.0.0.1:9120/api/status` → `gateway_running: true`, `auth_required: false` (loopback),
7 profiles multiplexed). Desktop already supports connecting to a **remote gateway over LAN or Tailscale**
with a session token or OAuth (`website/docs/user-guide/multi-connection-desktop.md:45`).

Every capability a–g is covered or mostly covered. Two of your plan's requirements are **not** covered:
**per-device least privilege** (the token gives full operator access) and a **per-action audit log**.
For those, put a thin allowlisting/auditing proxy in front of `/api/ws`. You don't need a new gateway
with its own session model.

---

## 1. Surfaces surveyed

| Surface | Where | Transport | Auth | Fit for Heimdall |
|---|---|---|---|---|
| **Gateway owner `/api/ws` (hermes-gateway-v1)** | `hermes_cli/web_routers/chat_ws.py:650` → `tui_gateway/ws.py::handle_ws` → `gateway/session_controls.py::AuthorityConnection` | WebSocket, JSON-RPC 2.0, newline-delimited frames; server→client `event` notifications + server→client requests | Dashboard auth gate: single-use ticket (`?ticket=`, 30 s, from `POST /api/auth/ws-ticket`), or `?token=`/Bearer session token, or native OAuth (RFC 8252) | **Best fit. Covers a–g.** |
| Webapp listener (gateway's own HTTP listener) | `gateway/webapp_listener.py` (docstring l.1-17) | same listener serves `/api/ws` + REST + browser Webapp | `webapp.host` loopback = no auth; wildcard / specific IP (e.g. Tailscale IP) / `webapp.public_url` = sign-in gate | Where the WS listens. Port 9120 by default |
| Standalone dashboard (`hermes dashboard`) | `hermes_cli/web_server.py`, docs `features/web-dashboard.md` | REST `/api/*`, `/api/ws`, `/api/pty` (PTY chat is POSIX-only, so not on native Windows) | Non-loopback bind fails closed unless an auth provider is set (basic / OAuth / OIDC / session-token) — `web_server.py:1005-1040` | Alternative host for the same `/api/ws`. The gateway Webapp listener is preferred |
| `api_server` platform | `gateway/platforms/api_server*.py`, default `127.0.0.1:8642` | REST + SSE: `/v1/chat/completions`, `/v1/responses`, `/v1/runs` (+`/events`, `/approval`, `/clarify`, `/steer`, `/stop`), `/api/sessions` (+`/chat`, `/chat/stream`, `/fork`, `/messages`), `/api/jobs` | `API_SERVER_KEY` bearer. `/api/peer` peer passes with `agents:message` / `agents:control` scopes (Nous provider only) | Only sees **its own** API sessions/runs, not the Desktop/TUI/CLI sessions. Not suitable as a dashboard over everything |
| ACP adapter | `acp_adapter/server.py`, `acp_adapter/gateway_server.py` ("ACP projection of the profile gateway") | stdio JSON-RPC (Agent Client Protocol), spawned by an IDE | process-local | Not network-reachable. IDE-oriented |
| Control socket | `gateway/control_socket.py` | Named pipe `\\.\pipe\hermes-gateway-<hash>` (Win) / unix socket. One JSON verb per connection (`identify`, `status`, `session-ticket`, …) | Filesystem/pipe ACLs. **Never TCP** by design | Local only. It mints the tickets local clients use (`hermes gateway attach --json`, `hermes_cli/gateway_runtime_attach.py`) |
| `hermes gateway tickets --serve` | `hermes_cli/gateway_runtime_tickets.py` | ticket minting over an SSH channel | SSH | A remote ticket path if you go via SSH instead of a token |
| Messaging platforms (Telegram etc.) | `gateway/platforms/*` | Bot APIs | pairing / allowlists | Chat-only: `/approve`, `/deny`, `/stop`, `/queue`. No structured data |

## 2. The hermes-gateway-v1 protocol (what Heimdall would speak)

- **Contract source of truth:** Pydantic models in `tui_gateway/contracts/` (`canonical.py`,
  `canonical_sessions.py`, `canonical_stored_reads.py`, `canonical_projections.py`, `events.py`,
  `server_requests.py`). Generated artifacts: `apps/shared/src/gateway-contract.openrpc.json` (OpenRPC,
  includes `x-canonical-methods` (54), `x-canonical-namespaces`, `x-server-requests`, `x-notifications`)
  and `apps/shared/src/gateway-contract.generated.ts`. **You can generate Kotlin data classes from the
  OpenRPC JSON**, and the TS client `apps/shared` `JsonRpcGatewayClient` is a working reference client.
- **Handshake:** connect `ws(s)://<host>:9120/api/ws?token=…` (or `?ticket=`, or subprotocol
  `hermes-gateway-ticket.<ticket>`). The server sends a `gateway.ready` event. The client sends
  `client.capabilities {server_requests: true}` if it will answer server→client requests, and optionally
  `client.capabilities {client: {name:"heimdall", version, kind}}`. Then `runtime.describe` returns
  `{instance_id, profile_id, authority_epoch, capabilities[], session_create{sources, parameters}}`.
  Gate features on capability strings: `session-transcript-v1`, `session-list-cursor-v1`,
  `session-list-picker-v1`, `client-identity-v1`, `client-activity-v1`, `plugin-rpc-v1`.
  (Docs: `website/docs/developer-guide/gateway-local-sessions.md:29-80`, `tui_gateway/AGENTS.md:26-70`.)
- **Event envelope** (`gateway/session_events.py:75-90`):
  `{"jsonrpc":"2.0","method":"event","params":{"type":…, "session_id":…, "payload":{…}, "seq":N, "replay_epoch":"…", "authority_epoch":…, "execution_generation":…}}`.
  Reconnect with `session.events.since {session_id, last_sequence, replay_epoch}`. It returns
  `events, truncated, snapshot_required, open_requests`. If `snapshot_required`, call `session.resume` again.
- **Profiles:** one gateway serves several profiles (`gateway_shared_with` lists 7 here). Most params take
  an optional `profile`. A dashboard/token socket gets `profile_scope: 'host'` (`chat_ws.py` ~l.680).
- **Errors:** WS close 4401 = bad auth, 4403 = Host/peer/request-guard rejection (`chat_ws.py:100-113`).
  RPC `4001 invalid_params` for unknown keys (strict schemas, `extra="forbid"`).

### Key methods (canonical unless marked *legacy fallback*)

| Need | Method | Params (required **bold**) / notes |
|---|---|---|
| list sessions | `session.list` | `scope` (`live` default \| `stored`), `limit`, `workspace`, `picker`, `query`, `cursor`, `include_hidden`, `profile`. Row (`CanonicalSessionListRow`): `session_id, id, title, source, started_at, message_count, running, model, cwd, workspace, git_branch, preview, last_reply, last_active_at, pinned` |
| session details | `session.info`, `session.stats`, `session.account_usage` | |
| subagents | `subagent.list` **session_id** → `{subagents:[{subagent_id, parent_id, depth, goal, delegation_id, model, started_at, status, tool_count, last_tool, accepting_steer, child_session_id}], delegations:[]}` (`gateway/session_ancillary.py:16-35, 612`). `subagent.tail` (last 16 KiB, live), `subagent.steer`, `subagent.interrupt` | Served by the authority's ancillary handlers, not in the canonical catalog but on the same socket |
| transcript | `session.transcript` **session_id**, `subagent_id?`, `cursor`, `limit` (1–500), `order` (oldest/latest), `inline_images` → `{rows, next_cursor, reset}`. Read-only, never attaches (`gateway/session_stored_reads.py`). Also `session.export` | |
| attach + live stream | `session.resume` **session_id** (`omit_messages`, `defer_history`) → `CanonicalSnapshot {session_id, messages, running, execution_generation, last_sequence, replay_epoch, subscription_id, pending, prompts, open_requests, todo_state, info}`; then events stream. `session.detach` | Many viewers may attach at once |
| send prompt | `prompt.submit` **session_id, text**, `submission_id` (idempotency), `queued`, `attachments`… → durable admission receipt. `prompt.receipt`, `prompt.cancel`, `prompt.steer_queued`, `prompt.replace_queued`, `session.steer` (mid-turn correction) | Receipt = admitted to FIFO, not completed |
| interrupt | `session.interrupt` **session_id, execution_generation** | generation comes from snapshot/event stamps |
| approvals | Pending: snapshot `prompts`/`open_requests`, or `approval.pending` **session_id** → `[{request_id, command, description, choices, allow_permanent}]` (`session_ancillary.py:201-223`). Answer: `approval.respond` **session_id, execution_generation, prompt_id, choice**. Also server→client request `approval` (only if client declared `server_requests:true`). Events `approval.cancelled`, `request.cancel`. `clarify.respond` for clarify questions | Pending approvals survive with zero viewers attached (docs l.83-87) |
| create session | `session.create` `cwd`, `source` (cli/tui/gui policy), `title`, `model`, `provider`, `toolsets`, `skills`, `request_id` (idempotent), `client`, … → snapshot | Requires `session:create` |
| projects/workspaces | *legacy fallback* `projects.list`, `projects.get`, `projects.tree`, `projects.project_sessions`, `projects.for_cwd` (in OpenRPC `methods`; reachable with a full interactive grant, `tui_gateway/ws_legacy_fallback.py`) | Use project folder as `cwd` in `session.create` |
| misc | `session.mutate` (title/model/workspace), `rollback.session_diff`, `cron.*`, `kanban.run`, `config.get`, `profiles.list`, `shell.exec`, `plugin.<id>.<name>` | `shell.exec`/`config.set` are why least privilege matters |

### Notification (event) types relevant to a dashboard
`message.start`, `message.delta`, `message.interim`, `message.complete`, `thinking.delta`, `reasoning.delta`,
`tool.start`, `tool.generating`, `tool.progress`, `tool.complete`, `tool.output_risk`,
`subagent.start`, `subagent.progress`, `subagent.thinking`, `subagent.tool`, `subagent.complete`, `subagent.spawn_requested`,
`approval.cancelled`, `request.cancel`, `status.update`, `session.info`, `session.title`, `session.usage`,
`session.control.update`, `session.reclaimed`, `sessions.changed`, `todo.updated`, `background.complete`,
`notification.show`, `error`, `gateway.ready` (full list: OpenRPC `x-notifications`, 79 entries).
Server→client requests: `approval`, `clarify`, `sudo`, `secret`, `vault.*`, `preview.*`, `terminal.read`,
`window.read`, `theme.*`, `tour`, `setup_beat`.

## 3. Auth model

- **Capabilities** stamped on the connection identity: `session:create, session:read, session:submit,
  session:control, session:approve, session:respond`, plus server-issued `session:operator`. Methods check
  them (`gateway/session_controls.py`, `session_busy_controls.authorize`, `session_ancillary.py`).
  Clients cannot request scopes in RPC params (`gateway-local-sessions.md:99-124`).
- **How a remote client gets an identity:** only through the dashboard gate.
  - **Session-token provider** (`plugins/dashboard_auth/session_token`, env
    `HERMES_DASHBOARD_SESSION_TOKEN`): `Authorization: Bearer`, `X-Hermes-Session-Token`, or `?token=` on
    `/api/ws`. A legacy-token socket gets **all six capabilities** (`chat_ws.py` ~l.664-672). No per-user identity.
  - Basic auth (`HERMES_DASHBOARD_BASIC_AUTH_*`) or Nous OAuth / OIDC → cookie session → `POST /api/auth/ws-ticket`
    → single-use 30 s `?ticket=` (`hermes_cli/dashboard_auth/ws_tickets.py`). Native apps can use the RFC 8252
    sign-in, with refresh tokens kept in `webapp/native-sign-in-tokens.json` (`gateway-local-sessions.md:113-120`).
  - Logins/verify failures are logged to `$HERMES_HOME/logs/dashboard-auth.log`. **Per-RPC actions are not
    audited** (only peer-pass `peer_control` events on `/api/peer`).
- **Reaching it over Tailscale:** either (A) `webapp.host: <tailscale-IP>` (the listener also keeps a loopback
  companion socket for native clients) plus an auth provider, or (B) keep loopback and front it with
  `tailscale serve` plus `webapp.public_url`, which engages sign-in on a loopback bind
  (`gateway/webapp_listener.py:1-17`). The Host header must match the bound host (DNS-rebinding guard).
  Use `hermes config set` for these settings.

## 4. Capability matrix

| # | Capability | Status | How / gap |
|---|---|---|---|
| a | List sessions incl. subagent/parent + status | **Partial** (mostly covered) | `session.list` (live/stored, `running`, `last_active_at`, cursor/search) + `subagent.list` per live parent (`parent_id`, `depth`, `status`, `child_session_id`). **Gaps:** session rows have no `parent_session_id`; subagent roster is live-only and per-parent (finished children come through `session.transcript {subagent_id}`); no cross-session tree in one call, so build it client-side. Live list is polled (Desktop polls ~1.5 s) plus the `sessions.changed` event. Unverified: whether sessions of the classic non-TUI `hermes` CLI not attached to the gateway owner appear as live; they do appear as `stored` |
| b | Fetch history/transcript | **Covered** | `session.transcript` (paged, compaction-aware, subagent-aware, concurrent read lane), `session.resume` snapshot, `session.export`. REST alternative `GET /api/sessions/{id}/messages` |
| c | Stream live output/activity | **Covered** (per session) | `session.resume` subscribes; `message.*`, `thinking/reasoning.delta`, `tool.*`, `subagent.*`, `status.update` events with `seq`/`replay_epoch` and `session.events.since` gap recovery. **Gap:** no single global firehose across all sessions; attach to each session of interest |
| d | Send prompt / queue message | **Covered** | `prompt.submit` (durable FIFO, idempotent `submission_id`, `queued`), `session.steer`, `prompt.steer_queued/replace_queued/cancel` |
| e | Interrupt/stop | **Covered** | `session.interrupt {session_id, execution_generation}`; `subagent.interrupt` for a child; `prompt.cancel` for queued input |
| f | List/answer approvals | **Covered** | `approval.pending` / snapshot `prompts` + `open_requests`; `approval.respond {…, prompt_id, choice}`; optional push via server→client `approval`. Approvals stay pending with no viewer attached. Also `clarify.respond`. (Bonus: plugin `ctx.register_approval_transport` can route approvals elsewhere, e.g. push notifications) |
| g | Create session in a project/workspace | **Covered** | `session.create {cwd, source, title, model, toolsets, request_id, client}`; projects via `projects.list` / `projects.tree` (legacy fallback, full grant) or `session.list {workspace}` |
| — | Per-device least privilege | **Missing** | Session token / dashboard login = full operator (`config.set`, `shell.exec`, legacy handlers). Peer passes are scoped but only for `/api/peer` → api_server sessions, and need the Nous provider |
| — | Audit log of remote actions | **Missing** | Only auth events are logged |

## 5. Plugin-based approach: feasibility

What a Hermes plugin can do (`hermes_cli/plugins_context.py`, `hermes_cli/plugin_rpc.py`, `hermes_cli/web_server_dashboard.py`):
1. **`ctx.register_rpc(name, handler)`** serves `plugin.<plugin_id>.<name>` on the same `/api/ws`
   (canonical namespace, capability `plugin-rpc-v1`, `tui_gateway/contracts/canonical.py:427`). The call is
   authorized against `session_id` first. `ctx.emit_to_session(session_id, event, payload)` pushes
   `plugin.<id>.<event>` to that session's viewers. Good for **extra** projections (e.g. a "global activity
   summary" or a session tree), but it rides the same full-operator token.
2. **Dashboard `api` router**: a plugin's `dashboard/manifest` `api` file exposing a FastAPI `router` is
   mounted at `/api/plugins/<name>/` behind the dashboard gate (`web_server_dashboard.py:1225-1260`).
   User plugins must be in `plugins.enabled`; project plugins never get backend import. WebSocket/streaming
   dashboard endpoints require `isolation: in_process` (`features/plugins.md:941-944`).
3. **`ctx.register_dashboard_auth_provider`** with `supports_token`/`verify_token` lets machine-bearer tokens
   reach the endpoints that provider marks token-authable, without a dashboard session (pattern: the
   `drain` provider). In principle a "heimdall" provider could issue per-device tokens for
   `/api/plugins/heimdall/*` only. That is real least privilege at the HTTP layer.
4. **`ctx.register_approval_transport`**: route approval prompts to Heimdall (push) while host policy stays in charge.

**Verdict:** feasible but not the best foundation. A plugin implementing a–g itself would have to reach into
session-authority internals (`gateway/session_*`). Those are private, fast-moving (0.23.x), and flagged
by `plugin_validate_private_imports.py`, so they would break on updates. Combining (2)+(3) is the only plugin
path to per-device least privilege, but it means re-implementing the streaming WS. Use plugins for add-ons
(approval-push transport, aggregated activity RPC), not as the core transport.

## 6. Recommendation

1. **Build Heimdall directly on hermes-gateway-v1 over `/api/ws`** on the gateway's Webapp listener (port 9120).
   Generate Kotlin models from `apps/shared/src/gateway-contract.openrpc.json`. Use OkHttp WebSocket, reconnect
   with `session.events.since`, and gate on `runtime.describe.capabilities`. Do not declare
   `server_requests:true` unless you implement the full request set; otherwise poll `approval.pending` /
   snapshot `prompts` and answer with `approval.respond`.
2. **Reach it over Tailscale** with the session-token provider (`HERMES_DASHBOARD_SESSION_TOKEN`, stored in
   Android Keystore) or the native OAuth sign-in. Bind `webapp.host` to the Tailscale IP, or use
   `tailscale serve` plus `webapp.public_url`.
3. **Optional thin PC proxy ("Heimdall bridge", a few hundred lines)**, only for the two missing requirements:
   it terminates Heimdall's per-device token, allowlists JSON-RPC methods per device role (read-only vs
   operator; always block `shell.exec`, `config.set`, `vault.*`, legacy fallback), writes an append-only audit
   log, and forwards frames byte-for-byte to loopback `/api/ws` with the real session token. No session model,
   no agent logic. It adds no Hermes coupling beyond method names.
4. **Plugin, later and optional:** an approval transport for push notifications, plus a
   `plugin.heimdall.overview` RPC for a cross-session tree/activity summary that fills gap (a)/(c).

### Open items to verify on-device
- Whether sessions of the classic prompt_toolkit CLI (not `--tui`) show up as `live` and are controllable,
  or only as `stored`.
- Run `runtime.describe` against the live gateway with a token to confirm the capability list.
- Check that `projects.*` legacy-fallback methods answer on a session-token socket.
