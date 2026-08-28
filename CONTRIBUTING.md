# Contributing

## Prerequisites

- **JDK 21** (Temurin recommended). A pinned Gradle toolchain builds against 21
  regardless of the JDK on your `PATH`; `foojay-resolver` will provision one if
  none is installed.
- **Docker** — the autoconfigure, auth, and admin integration tests use
  Testcontainers (PostgreSQL). Tests that need it are skipped, not failed, when
  Docker is unavailable.
- Node.js ≥ 20.19 if you touch `openspec/` (`npm install -g @fission-ai/openspec@latest`).

No global Gradle install is needed — use the committed wrapper (`./gradlew`).

## Build & test

```bash
./gradlew build                 # compile + test + assemble every module
./gradlew :pay-core:build       # one module
```

Run a single test class or method:

```bash
./gradlew :pay-core:test --tests 'dev.payspring.core.model.MoneyTest'
./gradlew :pay-stripe:test --tests '*StripeProcessorTest.refundsPartially'
```

- `pay-stripe` unit tests run offline against WireMock fixtures. The live smoke
  test (`StripeLiveSmokeTest`) runs only when `STRIPE_TEST_API_KEY` is set.
- Coverage gate: **80% line coverage** on `pay-core`, `pay-stripe`, `pay-auth`
  (JaCoCo, enforced by `check`/`build` once a module has test sources).
- `./gradlew spotlessApply` stamps the Apache-2.0 header on new files.

## Branching & pull requests

- Branch off `main`. One change (one `openspec/changes/<id>/`) per branch where
  practical.
- Keep `./gradlew build` and `openspec validate --all --strict` green.
- Commits are made only when a maintainer asks; don't push `main` directly.

## OpenSpec workflow

`openspec/` is the source of truth for *what* to build.

1. **Propose** — add `openspec/changes/<id>/` with `proposal.md`, `tasks.md`,
   optional `design.md`, and `specs/<capability>/spec.md` (delta requirements).
   `openspec validate <id> --strict` must pass.
2. **Implement** — work strictly from `tasks.md`, ticking boxes as they land.
   Every change ends in a compiling, tested, mergeable state.
3. **Archive** — after the change merges and deploys, run
   `openspec archive <id>`; it moves the deltas into `openspec/specs/`. Never
   edit `openspec/specs/` by hand.

See `openspec/project.md` and `openspec/changes/README.md` for the change
pipeline and resolved decisions, and `CLAUDE.md` for the architectural
boundaries that must hold.
