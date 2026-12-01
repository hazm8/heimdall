# hermes-gateway-v1 in :link

`:link` does not hand-write the wire. `gateway-contract.openrpc.json` is a verbatim
extract of Hermes's own contract (`apps/shared/src/gateway-contract.openrpc.json`): the
methods Heimdall sends, plus every schema their results reach.

`generate.py` turns that extract into the Kotlin models under
`link/build/generated/protocol`. Every build regenerates them (`:link:generateProtocol`),
so they cannot drift from the contract and are never edited.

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
- a new method worth sending needs an entry in `GatewayMethod` (ADR-0003's allowlist).

Closed sets (`enum` in the contract) become `String`, so a value Hermes adds later
degrades to a domain default instead of failing to decode. Add the mapping by hand if a
new value means something on the Thor.