# Change pipeline

Derived from `spring-boot-starter-pay-SPEC.md` §10 (Delivery Plan). Each change
ends in a compiling, tested, mergeable state.

| Order | Change | SPEC phase | Depends on |
|---|---|---|---|
| 1 | `bootstrap-build-toolchain` | §7 (partial) | — |
| 2 | `add-payments-core` | §10.1 | 1 |
| 3 | `add-payments-stripe` | §10.2 | 2 |
| 4 | `add-payments-autoconfigure` | §10.3 | 2, 3 |
| 5 | `add-auth` | §10.4 | 1 |
| 6 | `add-auth-autoconfigure` | §10.5 | 5 (bridge also 2) |
| 7 | `add-samples-demo-app` | §10.6 | 3, 4, 6 |
| 8 | `add-ci-and-publishing` | §10.7 | 1, 3 |

Changes 2–4 (payments) and 5–6 (auth) are two independent tracks; they can be
built in parallel and only rejoin at change 7.

## Toolchain (decided)
- **Java 21 (LTS)** — SPEC mandate, Spring Boot 3.3.x baseline, LTS, matches
  scaffold language features. Pinned via a Gradle toolchain.
- **Gradle 8.14.3** — newest release validated against the Spring Boot 3.3.4
  Gradle plugin and `io.spring.dependency-management`. Gradle 9 deferred until a
  Spring Boot 3.4+/4.0 bump.

Rationale detail: `bootstrap-build-toolchain/design.md`.

## Resolved SPEC open decisions
1. Ship `PayTeam` / `PayTeamMembership` (inert unless used) — `add-auth`.
2. Session cookies default; remember-me opt-in via key — `add-auth-autoconfigure`.
3. GitHub Packages for `0.1.x`; Maven Central documented for `1.0` —
   `add-ci-and-publishing`.
4. Minimum Spring Boot 3.3.x, no 3.2.x — `project.md` / `bootstrap-build-toolchain`.

## Validation
Run `openspec validate --strict` for each change before review. Archive with
`openspec archive <change-id>` once merged and deployed.
