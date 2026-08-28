# build-release Specification

## Purpose
The build toolchain and release pipeline: a pinned Java 21 / Gradle 8.14.3 multi-module `dev.payspring` build with coverage and publishing conventions, GitHub Actions CI on every push and pull request, and tag-triggered publishing of every library module to GitHub Packages.

## Requirements

### Requirement: Reproducible build via committed wrapper
The build SHALL be executable from a clean checkout with only a JDK (version ≥ 21)
and Docker installed, using the committed Gradle wrapper. No locally-installed
Gradle SHALL be required.

#### Scenario: Clean build on a fresh machine
- **WHEN** a contributor clones the repo and runs `./gradlew build`
- **THEN** the wrapper downloads Gradle 8.14.3
- **AND** a Java 21 toolchain is resolved or provisioned
- **AND** all six library modules plus the sample compile, test, and assemble

#### Scenario: Wrapper version is pinned
- **WHEN** `gradle/wrapper/gradle-wrapper.properties` is inspected
- **THEN** `distributionUrl` names `gradle-8.14.3-bin.zip`
- **AND** a `distributionSha256Sum` is present

### Requirement: Java 21 language level via toolchain
Every module SHALL compile at Java 21 source and target level via a pinned Gradle
toolchain, independent of the JDK on the contributor's `PATH`.

#### Scenario: Building with a newer JDK on PATH
- **WHEN** the contributor's `JAVA_HOME` points at JDK 24
- **THEN** the Gradle toolchain still compiles and tests against Java 21
- **AND** produced class files report major version 65

### Requirement: Version alignment through the Spring Boot BOM
All Spring, Jakarta, and test dependency versions SHALL be governed by the
`spring-boot-dependencies:3.3.4` BOM. Only dependencies absent from the BOM
(Stripe SDK, WireMock, Testcontainers modules) SHALL carry explicit versions,
declared in `gradle/libs.versions.toml`.

#### Scenario: A module omits a version for a managed dependency
- **WHEN** `pay-auth` declares `implementation("org.springframework.security:spring-security-core")` with no version
- **THEN** the build resolves the version managed by the 3.3.4 BOM

### Requirement: Publishable artifacts with compliant metadata
Each library module (`pay-core`, `pay-mail`, `pay-stripe`, `pay-autoconfigure`,
`pay-starter`, `pay-auth`, `pay-auth-autoconfigure`, `pay-admin`,
`pay-admin-autoconfigure`) SHALL publish a main jar, a `-sources` jar, a
`-javadoc` jar, and a POM containing name, description, the project URL
`https://github.com/CarlNaddy/spring-boot-starter-pay`, an Apache-2.0 license
entry, a developer entry for Carl Naddy, and SCM coordinates for that repo. The
`samples/demo-app` module SHALL NOT be published.

#### Scenario: Publishing to Maven Local
- **WHEN** `./gradlew publishToMavenLocal` runs
- **THEN** each library module produces main, sources, and javadoc jars
- **AND** each POM contains name, description, url, licenses, developers, and scm elements
- **AND** no artifact is produced for `samples:demo-app`

### Requirement: Apache-2.0 licensing
The repository SHALL contain an Apache-2.0 `LICENSE` at its root, and the build
SHALL provide a task that applies the standard Apache short header to every
`.java` source file. For `0.1.x` the header check SHALL NOT fail the build.

#### Scenario: License present
- **WHEN** the repo root is inspected
- **THEN** `LICENSE` contains the Apache License 2.0 text

#### Scenario: Header formatter available
- **WHEN** a new `.java` file without a header is added and the format task runs
- **THEN** the Apache short header is prepended

### Requirement: Module set registered up front
`settings.gradle.kts` SHALL include every module the change pipeline references —
`pay-mail`, `pay-admin`, and `pay-admin-autoconfigure` included — so later changes
add only source and dependencies, never new Gradle wiring.

#### Scenario: Empty module builds
- **WHEN** `bootstrap-build-toolchain` is done but `pay-mail` has no source yet
- **THEN** `./gradlew :pay-mail:build` succeeds
- **AND** the module already carries the publish configuration

### Requirement: Line-coverage gate
The build SHALL fail if line coverage falls below 80% for `pay-core`,
`pay-stripe`, or `pay-auth`.

#### Scenario: Coverage regression blocks the build
- **WHEN** a change lowers `pay-core` line coverage to 79%
- **THEN** `./gradlew build` fails at `jacocoTestCoverageVerification`
- **AND** the failure message names the module and the observed ratio

### Requirement: Dependency vulnerability report
The build SHALL produce an OWASP Dependency-Check report for every module. For the
`0.1.x` line the report SHALL NOT fail the build on CVSS score.

#### Scenario: Report generated without gating
- **WHEN** `./gradlew dependencyCheckAggregate` runs on `0.1.x`
- **THEN** an HTML and JSON report are written under `build/reports/`
- **AND** the task succeeds regardless of reported CVE severity

### Requirement: CI build on every push and pull request
A GitHub Actions workflow SHALL run `./gradlew build` on JDK 21 with Docker
available for Testcontainers, for every push and pull request, and SHALL fail on
any test failure or coverage-gate breach.

#### Scenario: Pull request from a fork
- **WHEN** a fork opens a PR with no access to repository secrets
- **THEN** the build runs, `pay-stripe` fixture-backed tests pass
- **AND** the Stripe live smoke test is skipped, not failed

#### Scenario: Push to main with secrets
- **WHEN** a commit lands on `main` and `STRIPE_TEST_API_KEY` is available
- **THEN** the live Stripe smoke test also runs

### Requirement: Reports published as build artifacts
Each CI build SHALL upload the JaCoCo coverage report and the OWASP
Dependency-Check report as downloadable artifacts.

#### Scenario: Inspecting coverage after a run
- **WHEN** a CI build completes
- **THEN** the run page has a JaCoCo report artifact and a dependency-check report artifact

### Requirement: Tag-triggered release to GitHub Packages
Pushing a `v*` tag SHALL publish all library modules — with `-sources` and
`-javadoc` jars and compliant POMs — to GitHub Packages at
`github.com/CarlNaddy/spring-boot-starter-pay`, at the version derived from the
tag, only after the build job for that commit is green.

#### Scenario: Releasing 0.1.0
- **WHEN** tag `v0.1.0` is pushed and its build passed
- **THEN** every `dev.payspring:*:0.1.0` library artifact is available from the repo's GitHub Packages
- **AND** each has attached sources and javadoc jars
- **AND** a GitHub Release with generated notes is created

#### Scenario: Release blocked by red build
- **WHEN** a `v*` tag is pushed but the build job for that SHA failed
- **THEN** the publish job does not run

### Requirement: Documented Maven Central path for 1.0
`PUBLISHING.md` SHALL document the Maven Central release process (Sonatype
`dev.payspring` namespace, GPG signing, staging validation) as the `1.0.0` target,
and the current GitHub Packages consumer instructions for the `0.1.x` line.

#### Scenario: Consumer on 0.1.x
- **WHEN** a developer follows `PUBLISHING.md` to consume `0.1.x`
- **THEN** they add the GitHub Packages repository with authentication and resolve `pay-starter`

### Requirement: Contributor onboarding and dependency automation
The repository SHALL contain `CONTRIBUTING.md` covering prerequisites (JDK 21,
Docker), how to run the full build and a single test, and the OpenSpec
propose → implement → archive workflow; plus a Dependabot config for the `gradle`
and `github-actions` ecosystems.

#### Scenario: New contributor runs one test
- **WHEN** a contributor follows `CONTRIBUTING.md` to run a single test
- **THEN** the documented `./gradlew <module>:test --tests '<FQCN>'` command works
