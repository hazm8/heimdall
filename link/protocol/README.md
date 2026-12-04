# hermes-gateway-v1 in :link

`:link` does not hand-write the wire. `gateway-contract.openrpc.json` is a verbatim
extract of Hermes's own contract (`apps/shared/src/gateway-contract.openrpc.json`): the
methods Heimdall sends, plus every schema their results reach.

Hermes's contract describes two surfaces with the same wire name: the legacy TUI
dispatcher (`methods`) and the session authority the Thor actually reaches on `/api/ws`
(`x-canonical-methods`). `generate.py` pins the authority's shape for the methods in
`AUTHORITY_SHAPES` and the legacy one for the rest; moving another method is a change to
that set, not a hand edit of the extract.

`generate.py` turns that extract into the Kotlin models under
`link/build/generated/protocol`. Every build regenerates them (`:link:generateProtocol`),
so they cannot drift from the contract and are never edited.

## The one allowlist

`allowlist.json` is the only place the method list is written down: each method and
the minimum Role it needs (ADR-0003).

```json
{ "session.list": "viewer", "prompt.submit": "operator" }
```

Two things are generated from it, so they cannot name different methods:

- the Thor's `GatewayMethod` enum, on every build (`:link:generateProtocol`);
- Bifrost's method table, `bifrost/allowlist_gen.go` (`cd bifrost && go generate ./...`).

The pinned contract has to name the same methods: a `:link` test fails when it does not,
and a Go test fails when Bifrost's table does not.

## What the extract leaves out

The extract keeps only the schemas a method's *result* reaches. `*Params` schemas are
dropped, so the adapter builds params by hand and the generated models say nothing about
them. That is deliberate (ADR-0004): a params model generated from the published
contract would be worse than none, because the contract is not always what the gateway
accepts.

`prompt.submit` is the proven case. Hermes's published `PromptSubmitParams` requires
only `session_id` and has no property for the request identity, yet
`gateway/session_controls.py:submission()` refuses a submit with no `submission_id`
(or `input_id`) as `invalid_params`, and refuses one from a connection that has not
attached to the Session as `permission_denied`. Re-pinning the extract cannot reveal
either rule, so the adapter writes those fields itself and two tests hold the line:
`FakeHermes` enforces the gateway's two admission rules, and `BifrostLiveTest` sends a
real Prompt through a running Bifrost.

When you need to know what a method accepts, read Hermes's gateway source next to the
contract. The pinned schema is the floor, not the ceiling.

## Regenerate the models

```bash
python3 link/protocol/generate.py
```

## Move to a newer Hermes protocol

```bash
python3 link/protocol/generate.py --from <hermes>/apps/shared/src/gateway-contract.openrpc.json
```

That re-pins the extract and the models together. Then check two things:

- a method the adapter sends and Hermes no longer offers, or a field that changed type,
  fails `./gradlew check` rather than the Thor;
- a new method worth sending needs an entry in `allowlist.json` (ADR-0003's allowlist),
  and `go generate ./...` in `bifrost/` afterwards.

Closed sets (`enum` in the contract) become `String`, so a value Hermes adds later
degrades to a domain default instead of failing to decode. Add the mapping by hand if a
new value means something on the Thor.