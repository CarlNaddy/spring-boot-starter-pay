## Why
The repository has no committed Gradle wrapper, no pinned JDK toolchain, and no
publishing or quality-gate configuration. Ad-hoc `.gradle` caches show three
different Gradle versions have been used. Every downstream implementation change
assumes one reproducible build; this change establishes it once and records the
version rationale.

## What Changes
- Add the Gradle wrapper (`gradlew`, `gradlew.bat`, `gradle/wrapper/*`) pinned to
  **Gradle 8.14.3**.
- Pin a **Java 21** toolchain in the root build so the build is reproducible on
  any installed JDK.
- Bump `io.spring.dependency-management` to `1.1.7`; keep the
  `spring-boot-dependencies:3.3.4` BOM import.
- Introduce a `gradle/libs.versions.toml` version catalog for Stripe,
  Testcontainers, WireMock, and test libraries.
- Add root conventions: UTF-8, `-parameters`, deprecation/unchecked warnings on,
  `withSourcesJar()` + `withJavadocJar()` for published modules.
- Configure `maven-publish` with full POM metadata (name, description, URL,
  Apache-2.0 license, developer, SCM) for every library module; exclude
  `samples:demo-app`.
- Register the modules the Pay-parity review adds — `pay-mail`, `pay-admin`,
  `pay-admin-autoconfigure` — in `settings.gradle.kts` with empty build files, so
  later changes only add dependencies. (Their code lands in
  `add-billing-notifications` and `add-admin-ui`.)
- Apply JaCoCo with an 80% line-coverage gate on `pay-core`, `pay-stripe`,
  `pay-auth`, plus an aggregated root report.
- Apply the OWASP Dependency-Check plugin, report-only for `0.1.x`.
- Migrate `samples/demo-app` sources from `io.paystarter.demo` to
  `dev.payspring.demo`.
- Record the toolchain rationale in `openspec/project.md` (done).

## Impact
- Affected specs: `build-release` (new)
- Affected code: root `build.gradle.kts`, `settings.gradle.kts`, new
  `gradle/wrapper/`, `gradlew`, `gradlew.bat`, `gradle/libs.versions.toml`, every
  module `build.gradle.kts` (publish + jacoco blocks), `samples/demo-app` sources
- No runtime or API impact on library consumers.
