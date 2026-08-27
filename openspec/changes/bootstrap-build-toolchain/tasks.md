## 1. Wrapper & toolchain
- [ ] 1.1 Run `gradle wrapper --gradle-version 8.14.3 --distribution-type bin`
- [ ] 1.2 Commit `gradlew`, `gradlew.bat`, `gradle/wrapper/gradle-wrapper.jar`, `gradle/wrapper/gradle-wrapper.properties`
- [ ] 1.3 Add `java { toolchain { languageVersion = JavaLanguageVersion.of(21) } }` to the `subprojects` block; drop the now-redundant `sourceCompatibility`/`targetCompatibility` lines
- [ ] 1.4 Verify `./gradlew --version` reports Gradle 8.14.3 and `./gradlew javaToolchains` resolves a 21 toolchain

## 2. Dependency management
- [ ] 2.1 Bump `io.spring.dependency-management` to `1.1.7` in the root `plugins` block
- [ ] 2.2 Keep the `spring-boot-dependencies:3.3.4` BOM import in the `subprojects` dependency-management block
- [ ] 2.3 Create `gradle/libs.versions.toml` with: `stripe-java = "33.x"` (pin the current 33 patch), `testcontainers` (BOM), `wiremock`, `assertj`, `junit-jupiter`, `spring-security-test`
- [ ] 2.4 Replace hard-coded versions in module build files with catalog references (the scaffold's `com.stripe:stripe-java:27.2.0` in `pay-stripe` becomes `libs.stripe.java`)

## 3. Build conventions
- [ ] 3.1 In `subprojects`: `tasks.withType<JavaCompile> { options.encoding = "UTF-8"; options.compilerArgs.addAll(listOf("-parameters", "-Xlint:deprecation", "-Xlint:unchecked")) }`
- [ ] 3.2 Add a helper (extension function or `buildSrc` convention plugin) that applies `java-library` + `maven-publish` + `jacoco` and calls `withSourcesJar()` / `withJavadocJar()`
- [ ] 3.3 Apply that helper to `pay-core`, `pay-stripe`, `pay-autoconfigure`, `pay-starter`, `pay-auth`, `pay-auth-autoconfigure`
- [ ] 3.4 Configure `publishing { publications { create<MavenPublication>("maven") { from(components["java"]); pom { name, description; url = "https://github.com/CarlNaddy/spring-boot-starter-pay"; licenses { Apache-2.0 }; developers { developer { id = "carlnaddy"; name = "Carl Naddy"; email = "nadobnykh@gmail.com" } }; scm { connection = "scm:git:https://github.com/CarlNaddy/spring-boot-starter-pay.git"; developerConnection = "scm:git:ssh://git@github.com/CarlNaddy/spring-boot-starter-pay.git"; url = "https://github.com/CarlNaddy/spring-boot-starter-pay" } } } } }`
- [ ] 3.5 Do NOT apply the publish helper to `samples:demo-app`
- [ ] 3.6 Add `LICENSE` (Apache-2.0 full text) at the repo root
- [ ] 3.7 Add a source-header check (Apache short header on every `.java`); wire as `check`-dependent but non-failing for `0.1.x`, and a `spotlessApply`/`licenseFormat` task to add missing headers

## 4. Quality gates
- [ ] 4.1 Apply `jacoco` to all modules; register `jacocoTestReport` (XML + HTML) and wire it to run after `test`
- [ ] 4.2 Add `jacocoTestCoverageVerification` with `minimum = "0.80".toBigDecimal()` on `LINE` counter for `pay-core`, `pay-stripe`, `pay-auth`; make `check` depend on it
- [ ] 4.3 Add a root `testCodeCoverageReport` aggregating the three gated modules
- [ ] 4.4 Apply `org.owasp.dependencycheck`; set `failBuildOnCVSS = 11.0` (report-only) for `0.1.x`; emit HTML + JSON report

## 5. Sample module alignment
- [ ] 5.1 Move `samples/demo-app/src/main/java/io/paystarter/demo/*` to `.../dev/payspring/demo/`
- [ ] 5.2 Update package declarations and imports in `DemoApplication` and `BillingEventListener`
- [ ] 5.3 Confirm no other module references `io.paystarter`

## 5a. Register modules added by the parity review
- [ ] 5a.1 Add `"pay-mail"`, `"pay-admin"`, `"pay-admin-autoconfigure"` to `settings.gradle.kts` `include(...)`
- [ ] 5a.2 Create each module dir with a minimal `build.gradle.kts` (just `dependencies { }`); the owning change fills it in
- [ ] 5a.3 Apply the publish + jacoco convention to `pay-mail`; apply publish (no coverage gate) to `pay-admin` / `pay-admin-autoconfigure`
- [ ] 5a.4 Coverage gate list stays `pay-core`, `pay-stripe`, `pay-auth` (add `pay-mail` if it grows non-trivial logic)

## 6. Verify
- [ ] 6.1 `./gradlew build` is green from a clean checkout with only JDK 21 + Docker available
- [ ] 6.2 `./gradlew publishToMavenLocal` produces main, `-sources`, and `-javadoc` jars for all six library modules and none for `demo-app`
- [ ] 6.3 Each generated POM passes `mvn org.apache.maven.plugins:maven-invoker-plugin` metadata checks (name/description/url/license/scm/developer present)
- [ ] 6.4 `openspec validate --strict` passes
