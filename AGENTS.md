# AGENTS.md

Instructions for AI agents (and humans) working on Heimdall. `CLAUDE.md` points
here. This file is the single source of truth.

## What Heimdall is

An open-source Android app for the **AYN Thor**, a dual-screen handheld. It
watches and steers **Hermes** agent Sessions running on a PC: the top screen
shows the Dashboard or Focus Mode, and the bottom screen shows the Action Deck.
It connects through **Bifrost**, a thin security proxy on the PC.

The goal is a codebase that a stranger can open, understand in an afternoon and
extend with confidence. Every change should move us towards that.

## Read before you work

1. [`GLOSSARY.md`](GLOSSARY.md) for the words we use. Use them exactly.
2. [`ARCHITECTURE.md`](ARCHITECTURE.md) for where things live and the invariants.
3. [`docs/adr/`](docs/adr/) for decisions already made. Don't silently undo one.
4. The **wayfinder map** (the GitHub issue labelled `wayfinder:map`) for where
   the project is heading and what's still undecided.

## Working the map

The project plan lives in the GitHub issue **"Heimdall v0.1: find the way to a buildable spec"**
(issue #1, label `wayfinder:map`). Its child issues are **tickets**: questions to decide, not code to write.

**To start:** say "carry on with Heimdall" or "work the map". To pick a ticket yourself, name it.

**How a session goes**
1. Read the map: Destination, Notes, Decisions so far.
2. Pick a ticket: the first one that is open, unblocked and unassigned (or the one Harry names).
3. Claim it before any work: `gh issue edit <n> --add-assignee @me`.
4. Resolve it according to its label:
   - `wayfinder:research`: an agent looks it up on its own.
   - `wayfinder:grilling`: a question-and-answer session with Harry. Never answer for him.
   - `wayfinder:prototype`: build something rough and throwaway to react to.
   - `wayfinder:task`: hands-on work that unblocks a decision (e.g. testing on the Thor).
5. Record it: post the answer as a comment, close the issue, and add one line to the map's "Decisions so far".
6. Add any new tickets the answer reveals, and move anything now clear out of "Not yet specified".

**Rules**
- One ticket per session (research tickets excepted).
- Refer to tickets by their title, not their number.
- Throwaway work goes on `research/*` or `probe/*` branches and is never merged.
- Feature code waits until the map produces a spec.
```

## Commands

```bash
./gradlew check          # THE gate: format, detekt, Android Lint, tests, architecture rules
./gradlew spotlessApply  # auto-fix formatting
./gradlew :app:installDebug
```

JDK 17, the Android SDK (API 34) and `python3` are required (`:link` generates its
wire models from the pinned Hermes contract; see `link/protocol/README.md`). A change is not done until
`./gradlew check` passes. Never weaken a rule to make it pass; fix the code, or
argue for changing the rule (with a reason) in `config/detekt/detekt.yml`.

## Codebase ethos

You are a steward of this codebase, not a visitor. Care about the person who
reads your code next, who may be a first-time contributor or another agent with
none of your context.

**Program strategically, not tactically.** Tactical programming gets the feature
working as fast as possible and leaves complexity behind; enough of those changes
and the codebase rots. Strategic programming treats working code as the minimum
and a good design as the goal. Spend roughly 10–20% of every task improving the
design around you. Never leave a mess "for later"; later never comes.

**Make modules deep.** A deep module hides a lot of behaviour behind a small,
simple interface. Before you add a function, class or module, apply the
**deletion test**: if you deleted it, would complexity vanish (a pass-through,
so don't add it) or reappear in every caller (it earns its keep)?

**A seam needs two adapters.** Don't add an interface "for flexibility" with one
implementation. Add it when something actually varies across it, for example
the Fake and Bifrost adapters behind `:link`.

**Complexity is the enemy.** Prefer fewer concepts over clever ones. If a change
feels like it needs a lot of new code, stop and look for a deeper design first.
Design interfaces twice: sketch a second, different shape before committing to
the first.

**Names are design.** Use `GLOSSARY.md` terms in code, tests, issues and commits.
If you need a domain word that isn't there, that's a design question: raise it,
don't invent a synonym.

**Leave it better.** Each file you touch should be a little clearer when you
leave: a better name, a removed dead branch, a sharper comment. Keep this
separate from the main change when it's more than trivial.

**Comments explain why, not what.** Interface docs say what a caller must know:
invariants, error modes, ordering. Don't narrate the code.

## Hard rules

- `./gradlew check` passes before every commit.
- Adding, removing or re-wiring a module means updating `ARCHITECTURE.md` and
  `allowedModuleDependencies` in `build.gradle.kts` in the same change.
- New domain term → `GLOSSARY.md`. Hard-to-reverse decision → an ADR in
  `docs/adr/`.
- Test through interfaces, not internals. A test that breaks on a harmless
  refactor is a bad test.
- No `TODO:` or `FIXME:` comments. Open an issue and link it, or fix it now.
- Heimdall never executes shell commands and never stores PC credentials beyond
  its own device token. Nothing sensitive goes in logs, backups or the repo.
- Talk to Hermes only through its own protocol (`hermes-gateway-v1`) via
  Bifrost. Never reach into Hermes internals.
- Keep changes small and focused: one concern per commit and per PR.
- **The issue tracker is the record.** A GitHub issue is the only place that says
  what is outstanding. A Kanban card is a runtime handle for one agent's work,
  and nobody reads it later. A finding, candidate, idea or bug that is not an
  issue does not exist: filing is part of the work, not a follow-up.
- **A card carries its issue before work starts.** The first line of the card
  body is `Issue: #<n>`, and that issue is open. No issue, no work — file it
  first, then claim the card.
- **A PR closes an issue.** `Closes #<n>` in the body; CI rejects a PR without
  one, because a change with no ticket behind it cannot be traced later.
- **A card closes only when its issue does.** Closing a card on its own loses the
  work.

## Agent skills

### Issue tracker

Issues live in GitHub Issues on `hazm8/heimdall`, managed with the `gh` CLI. See
`docs/agents/issue-tracker.md` for the commands and `docs/agents/workflow.md` for
the ticket → branch → gate → PR loop and the branch-hygiene rules.

### Domain docs

Single-context: one root `GLOSSARY.md` plus `docs/adr/`. See
`docs/agents/domain.md`.

### Which skill when

| Situation | Skill |
|---|---|
| Working the planning map | `wayfinder` |
| Unclear requirement, stress-testing a plan | `grilling` |
| Naming things, editing the glossary or ADRs | `domain-modeling` |
| Designing or reshaping a module's interface | `codebase-design` |
| Writing a feature or fixing a bug | `test-driven-development` |
| Turning decisions into buildable work | `to-spec`, then `to-tickets` |
