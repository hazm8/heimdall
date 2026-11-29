# Contributing to Heimdall

Thanks for wanting to help keep watch. Heimdall aims to stay small, clear and
easy to extend, so contributions are judged as much on how understandable they
are as on what they do.

## Before you start

1. Read [`AGENTS.md`](AGENTS.md). Its ethos and hard rules apply to humans too.
2. Skim [`GLOSSARY.md`](GLOSSARY.md) and [`ARCHITECTURE.md`](ARCHITECTURE.md).
3. For anything bigger than a small fix, open or comment on an issue first, so
   we can agree the design before you write the code.

## Making a change

- Branch from `main`, keep the change focused on one concern.
- Run `./gradlew check` until it's green. CI runs the same command.
- Write tests through the module's interface, not its internals.
- If you changed the module graph, a domain term or a hard-to-reverse decision,
  update `ARCHITECTURE.md`, `GLOSSARY.md` or `docs/adr/` in the same PR.
- Describe *why* in the PR, not just what.

## Optional: pre-commit hook

We ship a [lefthook](https://github.com/evilmartians/lefthook) config that runs
the formatter and detekt before each commit:

```bash
lefthook install
```

## AI-assisted contributions

Welcome. The same bar applies: you are responsible for every line you submit,
and it must read like it was written by someone who cares about this codebase.
