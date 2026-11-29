# Speak Hermes's own protocol, through Bifrost

Heimdall talks to Hermes using `hermes-gateway-v1`, the JSON-RPC-over-WebSocket protocol Hermes already exposes at `/api/ws` for its Desktop app and TUI. That protocol already covers listing and creating Sessions, Transcripts, live events, sending Prompts, interrupting, and answering Approvals. We do **not** build our own gateway with its own Session model. That would duplicate Hermes and drift out of sync with it.

Hermes's protocol has one gap that matters to us: a token grants full operator access (including shell and config methods), and only logins are audited. So Heimdall connects through **Bifrost**, a thin proxy on the PC that checks per-device tokens, allows only a whitelisted set of methods per device, writes an audit record of every action, and forwards everything else to the local `/api/ws` unchanged.

## Considered options

- **Custom gateway with its own REST API and Session model** (the original brief): rejected. It means a lot of code that only re-describes what Hermes already offers.
- **Connect straight to `/api/ws` over Tailscale with the dashboard token**: rejected as the default. It works, but gives a pocketable device full operator rights with no audit trail.
- **A Hermes plugin that implements everything**: rejected as the foundation. It would depend on private Hermes internals that change between releases. Plugins remain a good fit for add-ons (such as approval push or a cross-Session overview).

## Consequences

- Heimdall's `:link` module models `hermes-gateway-v1`, ideally generated from Hermes's OpenRPC contract (`apps/shared/src/gateway-contract.openrpc.json`).
- Bifrost must stay thin: if it starts growing domain logic, that logic belongs in Heimdall or upstream in Hermes.
