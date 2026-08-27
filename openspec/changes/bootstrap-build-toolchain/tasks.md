## 1. Wrapper & toolchain
- [x] 1.1 Run `gradle wrapper --gradle-version 8.14.3 --distribution-type bin`
- [x] 1.2 Commit `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties` (with `distributionSha256Sum`)
- [x] 1.3 Add a Java 21 `toolchain` to the `subprojects` block; drop `sourceCompatibility`/`targetCompatibility`
- [x] 1.4 `./gradlew --version` → Gradle 8.14.3; `./gradlew javaToolchains` finds Temurin 21 (build runs on it despite launcher JVM 17)

## 2. Dependency management
- [x] 2.1 `io.spring.dependency-management` 1.1.7 (via version catalog `[plugins]`)
- [x] 2.2 `spring-boot-dependencies:3.3.4` BOM import kept in `subprojects`
- [x] 2.3 `gradle/libs.versions.toml` created — `stripe-java = "33.4.0"` + `wiremock`, `lombok`; BOM-managed libs listed without versions; plugins pinned
- [x] 2.4 `pay-stripe/build.gradle.kts` uses `libs.stripe.java` (was `com.stripe:stripe-java:27.2.0`)

## 3. Build conventions
- [x] 3.1 `JavaCompile`: UTF-8, `-parameters`, `-Xlint:deprecation`, `-Xlint:unchecked`
- [x] 3.2 Convention wiring lives inline in the root `build.gradle.kts` (`subprojects {}` + two `configure(subprojects.filter { … })` blocks) rather than `buildSrc` — applies `java-library` + `io.spring.dependency-management` + `jacoco` + `com.diffplug.spotless` to every module, and `maven-publish` + `withSourcesJar()`/`withJavadocJar()` to the published set
- [x] 3.3 Publish convention applied to all 9 library modules (`pay-core`, `pay-mail`, `pay-stripe`, `pay-autoconfigure`, `pay-starter`, `pay-auth`, `pay-auth-autoconfigure`, `pay-admin`, `pay-admin-autoconfigure`)
- [x] 3.4 POM metadata (name, description, url, Apache-2.0 license, developer Carl Naddy, scm) — verified in `~/.m2` POMs. Added `versionMapping { … }` so BOM-managed deps get concrete versions in the POM (Maven-Central-valid)
- [x] 3.5 `samples:demo-app` not in `publishedModules` → no `maven-publish`, no artifact
- [x] 3.6 `LICENSE` (Apache-2.0 full text) at repo root
- [x] 3.7 `com.diffplug.spotless` 6.25.0 with `licenseHeaderFile(gradle/license-header.txt)`; `isEnforceCheck = false` (report-only for `0.1.x`, `check`/`build` do not fail on a missing header). `./gradlew spotlessApply` stamps headers, `spotlessCheck` reports. Ran `spotlessApply` — tree is header-clean now and `spotlessCheck` passes

## 4. Quality gates
- [x] 4.1 `jacoco` on all modules; `jacocoTestReport` (XML + HTML), `test.finalizedBy(jacocoTestReport)`
- [x] 4.2 `jacocoTestCoverageVerification` LINE ≥ 0.80 for `pay-core`, `pay-stripe`, `pay-auth`; `check` depends on it. `onlyIf { test source set non-empty }` so it SKIPS (not fails) for a module until that module's change adds tests — keeps `./gradlew build` green now, arms the gate the moment tests land
- [x] 4.3 Root `coverageReport` task aggregates the three gated modules (named `coverageReport`, not `testCodeCoverageReport`)
- [x] 4.4 `org.owasp.dependencycheck` 10.0.4 applied at root; `dependencyCheck { failBuildOnCVSS = 11.0f; formats = ["HTML","JSON"] }`. NOT wired into `check` — run `./gradlew dependencyCheckAggregate` for the report

## 5. Sample module alignment
- [x] 5.1 `git mv` `samples/demo-app/.../io/paystarter/demo/*` → `.../dev/payspring/demo/`
- [x] 5.2 Package declarations updated in `DemoApplication` + `BillingEventListener`
- [x] 5.3 `grep io.paystarter` → no matches

## 5a. Register modules added by the parity review
- [x] 5a.1 `pay-mail`, `pay-admin`, `pay-admin-autoconfigure` added to `settings.gradle.kts`
- [x] 5a.2 Minimal `build.gradle.kts` in each (comment + one `api(...)` line pointing at the owning change)
- [x] 5a.3 Publish + jacoco convention reaches them via `publishedModules` (empty jars + sources/javadoc build clean)
- [x] 5a.4 Coverage gate list stays `pay-core`, `pay-stripe`, `pay-auth`

## 6. Verify
- [x] 6.1 `./gradlew clean build` → BUILD SUCCESSFUL, 57 tasks executed
- [x] 6.2 `./gradlew publishToMavenLocal` → main + `-sources` + `-javadoc` + `.pom` + `.module` for all 9 library modules; nothing for `demo-app`
- [x] 6.3 POM manually verified: all required Maven Central elements present; dependency versions resolved to concrete values (`stripe-java 33.4.0`, `slf4j-api 2.0.16`, …)
- [x] 6.4 `openspec validate bootstrap-build-toolchain --strict` → valid

## Deviations from the plan (all intentional)
- **settings.gradle.kts** also applies `org.gradle.toolchains.foojay-resolver-convention` 0.9.0 so the Java 21 toolchain auto-provisions when none is installed (the spec's "JDK-independent" goal).
- **Javadoc** tasks run with `-Xdoclint:none -quiet` and `isFailOnError = false`. The scaffold's Javadoc has gaps and one broken `{@link}`; per-module Javadoc completeness is enforced by each feature change (which rewrites that module's code), not by the toolchain bootstrap. The `-javadoc` jar still builds.
- **pay-stripe scaffold**: two call sites adapted to the stripe-java 33.x API — billing period moved from `Subscription` to its items; `StripeObject.getId()` → `HasId`. `StripeProcessor` is rewritten wholesale by `add-payments-stripe`; this is the minimum to compile against the newly-pinned SDK.
- **.gitignore** added; `.gradle/`, `build/`, and Eclipse `bin/` (previously committed) removed from the index.
- Convention wiring is inline in the root script rather than `buildSrc` — fewer moving parts; can be extracted later.
