## Context
Greenfield Spring Boot library, six publishable modules + one sample, targeting
the Spring Boot 3.3.4 baseline pinned by the SPEC. No wrapper is committed and
local Gradle caches (8.9, 8.14, 9.2) show inconsistent developer environments.
The build must be reproducible and publishable to a Maven repository with
sources + javadoc.

## Goals / Non-Goals
- **Goals:** one pinned Gradle version via wrapper; JDK-independent Java 21 build;
  publishable artifacts with compliant POMs; enforced coverage floor; recorded
  version rationale.
- **Non-Goals:** Maven Central release automation (see `add-ci-and-publishing`);
  Gradle 9 migration; Kotlin DSL vs Groovy debate (stay Kotlin DSL, already in use).

## Decisions

### Decision: Gradle 8.14.3, not 9.x
Gradle 8.14.3 is the newest release the Spring Boot 3.3.4 Gradle plugin and
`io.spring.dependency-management` are tested against. Gradle 9 removed and changed
APIs that the 3.3.x plugin line predates; adopting it now means fighting
plugin-compatibility warnings for no v1 benefit.
- **Alternatives considered:** Gradle 9.2.0 (present in local cache) — rejected:
  couples an untested plugin combination into the baseline. Revisit when Spring
  Boot is bumped to 3.4+/4.0.
- **Trade-off:** we forgo Gradle 9's improved configuration cache and faster
  incremental builds until the framework bump.

### Decision: Java 21 toolchain, not source/targetCompatibility
A Gradle toolchain (`languageVersion = 21`) makes the build compile against 21
even when a contributor's `JAVA_HOME` is 17 or 24, and lets CI provision the JDK.
`sourceCompatibility`/`targetCompatibility` alone silently use whatever JDK runs
Gradle.
- **Alternatives considered:** Java 25 (LTS) — rejected: not validated against
  Spring Boot 3.3.4; SPEC mandates 21. Java 17 — rejected: scaffold already uses
  21-only pattern `switch`, and 21 is the framework baseline.

### Decision: `maven-publish` + convention helper, not a monolithic allprojects block
A small `buildSrc` convention plugin (or shared extension function) keeps each
module's build file to just its dependencies while centralising publish/jacoco
wiring. `samples:demo-app` opts out by not applying it.
- **Alternatives considered:** configure everything in root `subprojects {}` —
  rejected: harder to exclude the sample and to reason about per-module opt-in.

### Decision: coverage gate at 80% line, three modules only
Matches SPEC §1.1 ("&gt;80% line coverage on pay-core/pay-stripe/pay-auth").
Autoconfigure modules are exercised mostly by `@SpringBootTest` context loads and
are not gated to avoid brittle numbers.

### Decision: OWASP Dependency-Check report-only for 0.1.x
Wire the plugin now so CI has the report, but do not fail the build on CVSS
thresholds until the dependency surface stabilises at `1.0`.

## Risks / Trade-offs
- `gradle-wrapper.jar` is a binary in git; mitigated by also committing
  `gradle-wrapper.properties` with the distribution SHA-256 for verification.
- Pinning Gradle 8.14.3 means a later framework bump is a two-step migration
  (Gradle then Boot). Accepted; documented in `project.md`.

## Migration Plan
1. Add wrapper + toolchain, confirm `./gradlew build` still green.
2. Add publish + jacoco convention, confirm `publishToMavenLocal`.
3. Move sample package last (isolated, no downstream effect).

## Open Questions
- None blocking. Whether to adopt a `buildSrc` convention plugin vs an inline
  extension function is left to the implementer.
