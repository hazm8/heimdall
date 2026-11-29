# hermes-gateway-v1: filling the gaps (Heimdall issue #5)

Research date: 2026-11-29. Hermes 0.23.4 (8fc0374), HERMES_HOME `M:/hermes`, gateway PID 19504 on `127.0.0.1:9120`.
Builds on `hermes-interfaces.md`. Paths are relative to `M:/Hermes/hermes-agent`.

**Method.** Read-only. Live calls went through Hermes's own client (`hermes_cli.gateway_client.connect_gateway`
with an endpoint that was already discovered, so no gateway could be started). The script minted a one-use
`interactive` ticket over the local control pipe, the same way `hermes gateway attach` does. Methods called:
`runtime.describe`, `session.list` (live/stored), `session.info`, `session.active_list`, `subagent.list`,
`subagent.roster`, `approval.pending`, `projects.list`, `projects.tree`, `profiles.list`, `session.transcript`.
The SQLite store was opened read-only (`file:M:/hermes/state.db?mode=ro`). Nothing was mutated and no secrets
were printed. Scripts and raw output are in this folder: `probe_gw.py`, `probe_timing.py`, `probe1-4.json`,
`gen_kotlin_proto.py`, `GatewayModels.kt`.

### Correction to the earlier report: loopback still needs a credential on `/api/ws`
A bare `ws://127.0.0.1:9120/api/ws` returned **HTTP 403**. "Loopback = no auth" only describes the HTTP sign-in gate
(`/api/status` says `auth_required:false`). On the WS upgrade, loopback mode still requires one of these
(`hermes_cli/web_server_chat.py:204-362`):
- a one-use socket ticket (`POST /api/webapp/socket-ticket`, which itself needs the session token); or
- `?token=<in-process _SESSION_TOKEN>` (l.360); or
- a control-pipe ticket via subprotocol `hermes-gateway-ticket.<t>` (`hermes_cli/gateway_client.py:39-45, 284-310`).

REST `GET /api/sessions` also returns 401 without a token. **Consequence for Bifrost:** it must mint a control-pipe
ticket for each upstream dial (`hermes gateway attach --json`, or `gateway_runtime_attach.mint_ticket(scope="host")`),
or hold the dashboard session token. Bifrost runs on the PC, so the control-pipe route is the natural one.

---

## Q1. What `runtime.describe` reports (confidence: **high**, live output)
```json
{"instance_id":"a820d2e6…","profile_id":"M:\\Hermes","authority_epoch":83,
 "capabilities":["durable-admission-v1","event-replay-v1","local-cli-create-v1","acp-editor-policy-v1",
   "acp-session-mcp-v1","clarify-batch-v1","plugin-rpc-v1","session-client-v1","session-transcript-v1",
   "session-list-picker-v1","session-list-cursor-v1","client-identity-v1","client-activity-v1"],
 "session_create":{"sources":["acp","cli","gui","oneshot","tool","tui"],
   "parameters":["accept_hooks","api_key","base_url","checkpoints","client","client_env","cwd","cwd_explicit","editor",
     "follow_profile_config","ignore_rules","ignore_user_config","max_turns","model","pass_session_id","provider",
     "reasoning","request_id","row_cwd","run_budget","safe_mode","service_tier","skills","source","title","toolsets",
     "verbose","yolo"]},
 "skin":{…}}
```
- The list is hard-coded in `gateway/session_controls.py:591-602`, so every 0.23.4 gateway reports the same 13 strings.
- **Protocol version.** `runtime.describe` has no version field. The version is carried by (a) the WS subprotocol
  `hermes-gateway-v1` echoed on upgrade (`GATEWAY_WS_PROTOCOL`; Hermes's client refuses a mismatch,
  `gateway_client.py` `connect_gateway`), (b) the OpenRPC `info.version: "1"` (OpenRPC spec 1.3.2), and
  (c) the capability strings. Gate features on the capability strings.
- The `gateway.ready` payload on connect was `{change_events:true, heartbeat:true, replay_epoch:"eae1cf56…",
  session_authority:true, skin}` (`tui_gateway/ws.py:661-668`). `heartbeat:true` means the server answers
  client `gateway.ping` frames. The reference client gives up after 45 s without a reply (`ws.py:91-99`).

## Q2. Are classic (non-TUI) CLI sessions live and controllable? **Yes** (confidence: **high**)
- In 0.23.x the classic prompt_toolkit CLI is also a gateway client. `hermes_cli/cli_agent_setup_mixin.py:641`:
  `from hermes_cli.gateway_agent import GatewayAgent as AIAgent  # the gateway runs the turn`.
  `hermes_cli/gateway_agent.py:1-9`: "`run_conversation` submits `prompt.submit` and replays the gateway's event
  stream … The CLI process never builds an agent, never runs a tool and never writes `state.db`: the turn runs in the
  gateway." Turn payloads are committed as `cli_turn_v1` on the admission (`gateway/session_cli_turn.py:1-8`).
  The CLI has no in-process fallback ("no local fallback", `gateway_client.py`).
- So a CLI session is an authority session like Desktop's or the TUI's. A second viewer (Heimdall) can
  `session.resume` it, stream it, submit, interrupt and approve, subject to its capabilities.
- **How the gateway learns about sessions:** it owns them. The live feed is `authority.sessions` plus one batched
  SQLite read (`gateway/session_live_listing.py`). Nothing is "discovered" from outside.
- **Storage identity:** CLI, Desktop and TUI sessions are stored as `source="local"`. The origin is kept in
  `created_source`. state.db counts: `local/desktop` 113, `local/cli` 15, `local/tui` 1, plus legacy `cli/cli` 8.
  Live output rows show `source:"local"` or `"gui"`, so **a client cannot tell a CLI session from a Desktop one**
  through `session.list`.
- **Live/attached indicator:** live `session.list` rows contain only `session_id,id,title,source,started_at,
  message_count,model,running` (`session_controls.py:661-666`). There is no viewer/attached count. A live row
  disappears once its last viewer closed it and it is idle (`gateway/session_local_close.py:20-27`); it is then only
  in `scope:"stored"`, and `session.resume` brings it back.
- **`running` is narrow.** It is true only while an admission is `started`
  (`session_live_listing.py:_execution_state`). Observed: the parent of this task
  (`local-b09e3d…`, "Plan Heimdall project groundwork…") showed `running:false` while its async subagent (this run)
  was working. Its last admission was `completed` and `async_delegations.state='running'`. Use
  **`session.active_list`** instead. It returns `status ∈ working | waiting (approval/clarify open) | starting | idle`
  per live session (`gateway/session_active_list.py:15-48`). Combine it with `subagent.roster` (Q4) to show that a
  session is busy because of a subagent.

## Q3. Do `projects.list` / `projects.tree` work on a token-authenticated non-loopback socket? **Yes** (confidence: **medium-high**; from code, not tested over LAN)
- Both are legacy-sidecar handlers (`tui_gateway/methods_projects.py`). The authority answers `-32601` for them, and
  `tui_gateway/ws.py:395-417` then falls back to legacy dispatch **iff** `legacy_fallback_allowed(actor, method)`
  (`tui_gateway/ws_legacy_fallback.py:53-62`). That requires that the method is not in `session.*`/`prompt.*`/
  `message.*` (except `session.active_list`, `session.most_recent`, `session.events.stats`, `session.foreign.*`),
  not process-global, and that the actor holds the full **interactive** grant
  `{session:create, read, submit, control, approve, respond}` (`gateway/runtime_bootstrap.py:9-12`).
- Non-loopback (gated) sockets get that grant:
  - `?token=` that a session provider verifies, or a cookie-login `?ticket=`, stamps `{user_id, provider}` with no
    `capabilities` key (`web_server_chat.py:263-345`). `AuthorityConnection.__init__` then grants the default 5 caps
    plus `session:create` = the full interactive set (`gateway/session_controls.py:157-173`).
  - The loopback legacy-token path is explicitly stamped with all six (`hermes_cli/web_routers/chat_ws.py:666-672`).
  - `gateway_ws` passes `operator=True` and `profile_scope:'host'` (`chat_ws.py:673-705`).
- Only capability-less or `worker:adopt` connections are refused. Corroboration: this probe's control-pipe
  `interactive` ticket (same capability set) got `projects.list` (9 projects, `active_id`) and `projects.tree` (43 KB)
  successfully.
- ⚠ The same grant also reaches **project mutators** (`projects.create/update/delete/archive/add_folder/set_active…`)
  and every other legacy handler. Bifrost's allowlist has to block them.

## Q4. Building the Session → Subagent tree, and one status feed

### What the gateway exposes
| Need | Method | Notes (live-verified) |
|---|---|---|
| Which sessions have running children | **`subagent.roster`** `{profile?}` → `{sessions:[{session_id, subagents:n, background:n}]}` | Covers the whole app in one call, no attach needed (`tui_gateway/methods_subagents.py:122-147`). Live output: `[{"session_id":"local-b09e3d…","subagents":1,"background":0}]`. Legacy-fallback method; needs the interactive grant. Counts top-level (depth 0) children only. |
| Live children of one session, nested | `subagent.list {session_id}` | Rows have `subagent_id, parent_id (null at depth 0), depth, goal, delegation_id, model, started_at, status, tool_count, last_tool, accepting_steer, child_session_id`. `parent_id` → `subagent_id` builds the nested tree. Live: `sa-0-0b64bc5d`, `child_session_id:"20261129_192233_1be409"`. Also returns recently **failed** async `delegations`. |
| Finished child transcript | `session.transcript {session_id:<parent>, subagent_id}` | Works only if you already know the `subagent_id`. Wrong owner → `available:false` (verified). |
| Parent id of a stored session | **No WS method returns it for subagent rows.** | `session.list` (both scopes) excludes `subagent`/`kanban` sources and has no parent field. `projects.tree` rows carry `parent_session_id`/`_lineage_root_id`/`_branched_from`, but list only human sessions (23 rows, all `local`/`desktop`, none with a parent). The parent transcript does not contain subagent ids; async completions show only `deleg_xxxxxxxx` in a synthetic user message. |

### Where lineage is stored (read-only DB inspection)
- `state.db.sessions.parent_session_id`: set for all 49 `subagent` rows (and 38 telegram compression continuations).
  Child `20261129_192233_1be409` has `parent_session_id = local-b09e3d…` and `model_config._delegate_from` /
  `_subagent_id = sa-0-0b64bc5d…` (written at `tools/delegate_tool.py:368-382`).
  `persistence/conversation/sessions.py:1301` `subagent_session_ids()` uses this field.
- `async_delegations(delegation_id, parent_session_id, state, task_json, result_json…)`: background fan-outs.
- `resumable_subagents(subagent_id, state, record_json…)`: the subagent registry, including its goal.
- REST `GET /api/sessions` (dashboard plane, bearer/session token; `hermes_cli/web_routers/sessions.py:205`) can
  include subagent rows when `sessions.show_subagents` is on (`hermes_cli/session_listing.py:33-49`). It is a
  different auth plane from the WS, and the row shape there is unverified.

**Recommended tree strategy**
1. **Live tree (no Hermes change):** `session.active_list` for the roots. On `subagent.roster` hits, call
   `subagent.list` for that session and nest by `parent_id`. Persist every `subagent_id`/`child_session_id`/
   `delegation_id` you see on the device (from `subagent.list` and `subagent.start/complete` events) so finished
   children stay reachable through `session.transcript {subagent_id}`.
2. **Historical tree:** Bifrost runs on the PC, so it can serve a small read-only `GET /tree` from
   `state.db` (`parent_session_id`, `async_delegations`), opened `mode=ro`. The cleaner alternative is a Hermes plugin
   RPC `plugin.heimdall.tree` (capability `plugin-rpc-v1` is present). Reading the private schema couples you to
   0.23.x; the plugin is the more stable seam.

### One feed of status changes
- **There is a global broadcast.** `sessions.changed` is sent to every attached transport with empty payload `{}`
  when a digest of list-relevant `sessions` columns changes. It is checked every 0.5 s and rate-limited to at most one
  per 2 s with a trailing edge (`tui_gateway/change_watcher.py:455-510`). The siblings `projects.changed`,
  `platforms.changed`, `cron.changed` etc. are global too. `gateway.ready.change_events:true` advertises this. It is a
  *"something changed, re-read"* tick with no session ids and no status. It did not fire during a 30 s idle window
  while only a subagent row was being written, so treat it as a hint and keep a slow backstop poll.
- **Per-session detail** (`status.update`, `message.*`, `tool.*`, `subagent.*`, approvals) still requires
  `session.resume` on each session. There is no cross-session firehose.
- **Polling is cheap** (10 calls each, loopback, 11 live sessions):

  | call | median | max | bytes |
  |---|---|---|---|
  | `session.list` (live) | 3.4 ms | 7.8 ms | 3.7 KB |
  | `session.active_list` | 3.2 ms | 13.4 ms | 4.5 KB |
  | `subagent.roster` | 3.9 ms | 4.2 ms | 137 B |
  | `session.list` stored, picker, limit 50 | 199 ms | 375 ms | 35 KB |

  The live feeds walk the in-memory authority and do one SQLite read per 256 sessions (`session_live_listing.py`).
  **Recommended feed:** on `sessions.changed`, plus every 5–10 s as a backstop, call `session.active_list` +
  `subagent.roster` (~8 ms, ~5 KB together). Attach (`session.resume`) only to sessions that are open on screen or
  `waiting`. Avoid polling the stored picker. Note that RPCs on one socket dispatch **serially**
  (`tui_gateway/ws.py:95-105`), so put long transcript reads on a second socket.

## Q5. Can the OpenRPC contract generate usable Kotlin models? **Yes, with a small custom generator** (confidence: **high**)
**Contract facts** (`apps/shared/src/gateway-contract.openrpc.json`, 1.31 MB, generated from Pydantic by
`scripts/gen_gateway_contracts.py`):
- OpenRPC 1.3.2. 265 `methods` (legacy-sidecar shapes) plus **54 `x-canonical-methods`**, 1 `x-canonical-namespaces`
  (`plugin.{id}.{name}`), 16 `x-server-requests`, 79 `x-notifications`. 916 component schemas (845 objects).
- Pydantic v2 JSON Schema (2020-12 style), no `$schema`/`$defs`; refs are `#/components/schemas/X`. `anyOf` ×2159,
  almost all `T | null` (1257 string, 234 int, 192 bool, 146 ref…). `oneOf`+`discriminator` ×10 only, all in
  connectors/connector-policy/goal-wait schemas. `additionalProperties:false` on 790 schemas. `enum` ×115, `const` ×29.
- **Pitfall:** 25 method names appear in both lists with different schemas, among them `session.list`,
  `session.resume`, `prompt.submit`, `session.create`, `approval.respond`, `session.interrupt`. For example,
  legacy `session.list` → `SessionListResult` versus canonical → `CanonicalListResult` (`scope`, `next_cursor`,
  `CanonicalSessionListRow`). Validating the live `session.list` response against the legacy schema gives
  **12 errors**. With canonical-first resolution, all **13 live responses validated cleanly** (jsonschema
  Draft2020-12, including `additionalProperties:false`).
- Heimdall's working set (22 methods + 21 notifications) closes over **117 schemas with zero `oneOf`/discriminators**.

**Tool options**
- *openapi-generator:* no OpenRPC input. You would have to wrap the schemas in a fake OpenAPI document. It produces
  Retrofit/HTTP-shaped output and handles nullable `anyOf` poorly. Not recommended.
- *quicktype (JSON Schema → Kotlin/kotlinx):* workable for `components.schemas`, but it renames and merges types and
  knows nothing about canonical-vs-legacy method selection. Adds a Node tool to the build.
- *Hand-written kotlinx models:* fine for about 15 classes, but they drift silently as 0.23.x moves quickly.
- **Recommended: a ~120-line custom generator** (Python or a Gradle task in Kotlin) that reads the OpenRPC file,
  **lets `x-canonical-methods` override `methods`**, takes the reference closure of an explicit method/event
  allowlist, and emits `@Serializable` data classes (snake_case → camelCase with `@SerialName`; optional or nullable
  → `T? = null`; string enums → `enum class`; multi-type unions → `JsonElement`). It also emits a method → params/result
  table. Decode with `Json { ignoreUnknownKeys = true; explicitNulls = false }`: the server omits null fields and
  adds new ones between releases. Check the generated file into the repo, regenerate per Hermes release and review
  the diff. Prototype in this folder: `gen_kotlin_proto.py` → `GatewayModels.kt` (117 classes, 0 TODO unions). It was
  not compiled because there is no kotlinc on this host. Dispatch the `event` envelope (`params.type`) by hand with
  a `when(type)` over the `x-notifications` names.

---

## Resolution
Tested read-only against the live 0.23.4 gateway (raw output in `heimdall-research/`).
1. `runtime.describe` → 13 capabilities (`session-transcript-v1`, `session-list-cursor-v1`, `plugin-rpc-v1`, `client-identity-v1`…). It has no version field; the version is the `hermes-gateway-v1` subprotocol plus capabilities.
2. Classic CLI sessions are fully live and controllable. The CLI is itself a gateway client and turns run in the gateway. They list as `source:"local"`, the same as Desktop sessions. Live `running` misses async subagent work, so use `session.active_list` (`working/waiting/starting/idle`).
3. `projects.*` should work on any gated token/ticket socket: those get the full interactive grant, which unlocks legacy fallback (from code, not tested over LAN). Project mutators are reachable too, so Bifrost must allowlist.
4. No WS method returns stored subagent parentage; it exists only in `state.db` (`parent_session_id`, `_subagent_id`). Live tree: `subagent.roster` → `subagent.list` (`parent_id`). Feed: global `sessions.changed` tick, then `active_list` + `roster` (~8 ms).
5. Generate kotlinx models with a small custom script: canonical methods override legacy ones, plus an allowlist closure (117 schemas, no discriminators). Prototype included.
Correction: loopback `/api/ws` still needs a ticket/token (bare dial → 403). Bifrost should mint control-pipe tickets.

## New questions
- How should Bifrost authenticate upstream: mint a control-pipe ticket per dial (`hermes gateway attach --json`, `scope=host`), or hold `HERMES_DASHBOARD_SESSION_TOKEN`? Which one survives gateway restarts and `authority_epoch` changes better?
- Is a `plugin.heimdall.tree`/`overview` RPC (parentage + async delegations from the store) worth it, versus Bifrost reading `state.db` read-only?
- Should Heimdall tell CLI from Desktop sessions? Only `created_source` in the DB has that; no RPC exposes it.
- Does `sessions.changed` fire for subagent-row-only activity? It did not in a 30 s window. Does it fire across all 7 multiplexed profiles or only the launch profile?
- Do `subagent.roster`/`active_list` cover the other profiles on a `profile_scope:'host'` socket when called with `profile=` for each one?
- Turn ordering: RPCs on one socket are serial. Does Heimdall need two upstream sockets (control vs heavy reads) through Bifrost?
