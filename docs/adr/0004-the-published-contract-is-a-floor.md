# The published contract is a floor, not the wire

Heimdall pins Hermes's `gateway-contract.openrpc.json` and generates the models for every
schema a method's *result* reaches. `*Params` schemas are left out of the extract, so the
Bifrost adapter builds params by hand.

That is a choice, not an omission. Hermes's published params schemas describe what its
Python handlers accept in general; they do not always describe what the gateway enforces
for a given call. `prompt.submit` proves it: `PromptSubmitParams` requires only
`session_id` and has no property for the request identity, while
`gateway/session_controls.py:submission()` refuses a call with no `submission_id` (or
`input_id`) as `invalid_params`, and refuses one from a connection that has not attached
to the Session as `permission_denied`. Generating a `PromptSubmitParams` model from the
published schema would have made the missing field look correct, and the Deck would keep
being refused silently.

## Considered options

- **Keep `*Params` in the extract and generate them.** Rejected as the fix for this
  class of bug: it makes the dangling refs resolve, but the generated model would omit
  fields the gateway requires, so it would mislead rather than check. It is a reasonable
  later change for methods whose params the contract does describe, but it cannot be
  the safety net.
- **Accept that the published contract is incomplete and prove the call live.**
  Chosen. The adapter writes the params the gateway actually requires, `FakeHermes`
  enforces the gateway's admission rules so a hermetic test fails when the adapter stops
  sending them, and `BifrostLiveTest` sends one real Prompt through a running Bifrost.
- **File the gap upstream and wait.** Hermes should publish the field, but Heimdall
  cannot block on that: the Thor is refused today.

## Consequences

- A hand-built params object is only as good as the test beside it. Every admission rule
  an adapter relies on gets a rule in `FakeHermes`, with the Hermes source it mirrors
  named in a comment.
- The live test is opt-in (`BIFROST_ADDRESS` and `BIFROST_CODE`), so `./gradlew check`
  stays hermetic; running it is part of verifying a protocol change on the PC.
- Re-pinning the contract still catches result-shape drift, which is what the extract is
  for. It does not catch param drift, and nobody should assume it does.
