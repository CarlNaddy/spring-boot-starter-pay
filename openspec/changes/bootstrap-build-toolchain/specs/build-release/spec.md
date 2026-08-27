## ADDED Requirements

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
`-javadoc` jar, and a POM containing name, description, project URL, Apache-2.0
license, at least one developer entry, and SCM coordinates. The
`samples/demo-app` module SHALL NOT be published.

#### Scenario: Publishing to Maven Local
- **WHEN** `./gradlew publishToMavenLocal` runs
- **THEN** each library module produces main, sources, and javadoc jars
- **AND** each POM contains all required Maven Central metadata elements
- **AND** no artifact is produced for `samples:demo-app`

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
