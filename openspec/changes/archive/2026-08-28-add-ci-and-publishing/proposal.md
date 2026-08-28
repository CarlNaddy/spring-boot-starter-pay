## Why
The library needs reproducible CI and a real release path (SPEC §7, §1.1
"Packaging"). `bootstrap-build-toolchain` set up local publishing; this change
adds the GitHub Actions pipeline, secret-aware test matrix, and the artifact
release flow, and resolves SPEC open decision #3 (GitHub Packages for `0.1.x`,
Maven Central documented for `1.0`).

## What Changes
- `.github/workflows/build.yml` — on push / PR: `./gradlew build` on JDK 21 with a
  Docker service for Testcontainers; uploads JaCoCo + Dependency-Check reports.
- Secret-aware `pay-stripe` tests: pass `STRIPE_TEST_API_KEY` from repo secrets
  when available (push to `main` / tags), skip the live smoke test otherwise
  (fork PRs run fixtures only).
- `.github/workflows/publish.yml` — on tag `v*`: publish every library module
  (`pay-core`, `pay-mail`, `pay-stripe`, `pay-autoconfigure`, `pay-starter`,
  `pay-auth`, `pay-auth-autoconfigure`, `pay-admin`, `pay-admin-autoconfigure`)
  to **GitHub Packages**; attach `-sources` / `-javadoc`; create a GitHub Release
  with generated notes.
- `PUBLISHING.md` — GitHub Packages consumer + release instructions for `0.1.x`
  (repo `github.com/CarlNaddy/spring-boot-starter-pay`), plus the Maven Central
  path for `1.0.0` (Sonatype namespace `dev.payspring`, GPG signing,
  `central-publishing` plugin), kept as documentation until the `1.0` milestone.
- `CONTRIBUTING.md` — build prerequisites (JDK 21, Docker), how to run a single
  test, branch/PR conventions, `openspec` workflow pointer.
- Dependabot config for Gradle + GitHub Actions.
- Branch protection notes (README badge for build status + coverage).

## Impact
- Affected specs: `build-release` (extends `bootstrap-build-toolchain`)
- Affected code: `.github/workflows/*.yml`, `.github/dependabot.yml`,
  `PUBLISHING.md`, `CONTRIBUTING.md`, root `build.gradle.kts` (GitHub Packages
  repository block, version-from-tag logic)
- Depends on `bootstrap-build-toolchain`; the test matrix depends on
  `add-payments-stripe`.
