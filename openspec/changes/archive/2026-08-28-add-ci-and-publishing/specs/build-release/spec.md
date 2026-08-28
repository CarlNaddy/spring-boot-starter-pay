## ADDED Requirements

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
