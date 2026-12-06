# Workflow: tickets, branches and the gate

How work moves through this repo. `AGENTS.md` holds the rules; this file holds
the steps.

## The one rule

**The GitHub issue is the record.** A Kanban card is a runtime handle for one
agent's work: it may exist for minutes, and nobody reads it later. If something
is not an issue, it does not exist — filing it is part of the work.

If you find yourself reading a Kanban board to learn what is outstanding, the
system has failed and the fix is an issue, not a board column.

## 1. Introducing a new ticket

File an issue when one of these is true:

- a review, research pass or grilling produced a finding;
- a bug you cannot fix in the next ten minutes;
- a decision only Harry can make;
- work larger than one commit.

Not an issue: a typo you are already fixing, a question you can answer yourself.

**Steps**

1. Check for a duplicate: `gh issue list --search "<words>" --state all`.
2. Pick one label — `ready-for-agent`, `wayfinder:task`, `wayfinder:grilling`,
   `wayfinder:research`, `bug`.
3. Write the body with four headings (below).
4. File it: `gh issue create --title "..." --label <label> --body-file <path>`.
5. If it is a decision or a review candidate, add one line to the map (issue #1)
   so it is visible from the map rather than from memory.

**The body**

```markdown
## Problem
What is wrong, with file:line evidence. No adjectives.

## Acceptance criteria
Numbered, and each one checkable by a command or something visible on the Thor.
"Works properly" is not an acceptance criterion.

## Verification
The exact evidence that closes this: the command to run, the output to paste,
the screenshot to take. State the closing rule — "no device output, issue stays
open" — so a worker cannot close it on a promise.

## Not in scope
What this ticket deliberately leaves alone, so the next reader does not assume
it was forgotten.
```

One issue, one concern. If the body needs two "and"s in the title, it is two
issues.

## 2. Issue to merged code

1. Claim it: `gh issue edit <n> --add-assignee @me`.
2. Branch from an up-to-date `main`: `git switch main && git pull && git switch -c fix/<n>-slug`.
3. Commit in small steps, each one a coherent change.
4. Run the gate (both halves — see below).
5. Push: `git push -u origin HEAD`.
6. Open the PR with `Closes #<n>` in the body.
7. Wait for **both** checks to go green on the PR page.
8. **Rebase and merge**, then delete the branch.
9. `git switch main && git pull`.

The gate, in full:

```bash
. /m/harry/toolchains/env.sh
./gradlew check
export PATH="/m/harry/toolchains/go/bin:$PATH"
cd bifrost && go test ./...
```

`./gradlew check` does not touch `bifrost/` — it is a Go module Gradle does not
build (ADR-0003). Running only the Gradle half is how an untested method table
reaches `main`.

## 3. Branch hygiene

- `main` is the trunk. Nothing is committed to it directly; everything arrives
  through a merged PR.
- One branch serves one issue. A branch serving two is a sign the issues should
  have been one, or the work should have been two PRs.
- Branch from a fresh `main`. A week-old branch is a merge conflict you have not
  met yet — refresh it or delete it.
- Never force-push a branch someone else might be reading.
- Delete the branch after merge; `main` is the record, not the branch list.
- Throwaway work goes on `research/*` or `probe/*` and is never merged.

**Prefixes:** `feat/`, `fix/`, `refactor/`, `docs/`, `ci/`, `test/`, plus the
non-merged `research/` and `probe/`.

**The one working tree.** Only one agent may hold `M:/Heimdall` checked out at a
time. While a Kanban worker is running there:

- do not edit files — your change gets swept into its commit;
- do not `git switch` — you will move the files under it;
- do not `git reset --hard` — you will delete uncommitted work that exists
  nowhere else;
- to publish a branch, push a ref without switching:
  `git push origin HEAD:refs/heads/<branch>`.

Check first: `git status --short` empty and no card `running` on the board.

## 4. Where Kanban fits

Kanban dispatches work and shows what is running now. It is not a record.

- Every card body starts with `Issue: #<n>`, pointing at an open issue.
- The card is how an agent gets its work; the issue is what the work is.
- Close the issue when the work lands. The card follows.
- A board full of `blocked` cards that no longer correspond to open issues is
  debt — archive them.

## 5. Guardrails

**Enforced by machine today**

| Guardrail | Where | Fails how |
|---|---|---|
| Format, detekt, Android Lint, tests, architecture rules | `./gradlew check` | Locally, and the `check` CI job |
| Bifrost Go tests | `go test ./...` | The `bifrost` CI job |
| A PR must close an issue | `check.yml`, `Every PR closes an issue` | Red PR before the build starts |
| `main` changes only through a PR whose `check` and `bifrost` are green | Branch protection on `main` (#72) | GitHub refuses the push or the merge; an admin can override |
| A card must carry an open issue | `tracking_audit.py`, every 2h | Telegram message |

Because `main` has required checks, a Kanban card can use a PR completion
contract (`hazm8/heimdall` or the PR URL): it completes only once that PR's
required checks pass.

**Not yet enforced — recommended next**

1. **A PR template** so the body headings are not remembered, they are filled.
2. **Archive superseded cards** so the audit stays quiet.

## 6. When it goes wrong

| Symptom | What to do |
|---|---|
| CI red | Open the failing check's log, fix on the same branch, push — the PR updates itself. |
| Merge conflict | `git switch main && git pull`, back to the branch, `git rebase main`, resolve, `git push --force-with-lease`. |
| Merged with no issue | File the issue now, then `gh pr edit <n> --body` to add `Closes #<new>`. Write the reason in the issue. |
| PR merged, issue still open | Close it with a comment linking the merge commit. The PR closes it automatically only if the wording was exact. |
| Audit nags about a card | Tie the card to its issue, or archive the card if the issue supersedes it. |
