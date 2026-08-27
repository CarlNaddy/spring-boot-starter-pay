# Project Context

## Purpose
`spring-boot-starter-pay` is a processor-agnostic payments layer for Spring Boot,
plus an optional, fully independent auth starter (password login + OAuth2 social
login). It is the Spring equivalent of Rails' Pay + Devise gems: an app can adopt
billing without taking an opinion on authentication, or adopt auth without
billing.

The authoritative scope for the `1.0` release is `spring-boot-starter-pay-SPEC.md`
at the repository root. Every capability described under `openspec/` traces back to
a section of that spec.

## Tech Stack
- **Language:** Java 21 (LTS). Source and bytecode level `21`; a pinned Gradle
  **toolchain** builds against 21 regardless of the JDK on `PATH`.
- **Build:** Gradle **8.14.3** via the committed wrapper. Multi-project build,
  `java-library` for every module. `io.spring.dependency-management` (1.1.7)
  imports the `spring-boot-dependencies:3.3.4` BOM for version alignment.
- **Framework:** Spring Boot **3.3.4** (baseline; 3.2.x is explicitly *not*
  supported). Spring Framework 6.1, Spring Security 6.3, Spring Data JPA.
- **Persistence:** JPA / Hibernate 6.5, PostgreSQL, Flyway. Migrations ship
  in-jar under `db/migration/pay` (payments) and `db/migration/pay_auth` (auth).
- **Payments SDK:** `com.stripe:stripe-java:27.2.0`, confined to `pay-stripe`.
- **Observability:** Micrometer + Spring Boot Actuator.
- **Testing:** JUnit 5, AssertJ, Testcontainers (PostgreSQL), WireMock (Stripe
  fixture replay), `spring-security-test`.
- **Lombok:** available (`compileOnly` + annotation processor) but used sparingly;
  entities keep hand-written accessors.

## Toolchain decision — why these versions
- **Java 21** — mandated by the SPEC, current LTS, matches the Spring Boot 3.3.x
  baseline, and the scaffold already relies on 21-only features (pattern
  `switch`). Nothing in `1.0` scope needs a newer JDK. Java 25 is deliberately
  not adopted: the pinned Spring Boot 3.3.4 line is not validated against it.
- **Gradle 8.14.3** — the newest release the Spring Boot 3.3.4 Gradle plugin and
  `io.spring.dependency-management` are validated against. Gradle 9.x is deferred;
  it is only worth adopting together with a Spring Boot 3.4+/4.0 bump, which is
  out of scope for `1.0`. (Local `.gradle` caches for 8.9 / 8.14 / 9.2 are
  ad-hoc developer runs and are not authoritative — the wrapper is.)

## Module layout
```
pay-core                 interfaces + JPA entities + domain events; NO Spring Boot dep
  pay-stripe             StripeProcessor implements PaymentProcessor
  pay-autoconfigure      @AutoConfiguration, PayProperties, webhook endpoint, metrics, health
    pay-starter          dependency aggregator that consuming apps depend on
pay-auth                 PayUser, UserDetailsService, OAuth2UserService, registration/verify/reset/lockout
  pay-auth-autoconfigure SecurityFilterChain defaults, mail autoconfig, PayCustomer bridge
samples/demo-app         runnable end-to-end example (NOT published)
```
Hard rules:
- `pay-core` must never depend on Spring Boot (only `spring-context`,
  `spring-data-jpa`, `jakarta.persistence`).
- Consuming application code depends only on `dev.payspring.core.*` /
  `dev.payspring.auth.*` types — never on `com.stripe.*`.
- The two starters are composable but not coupled: removing either jar leaves the
  other fully functional.

## Conventions
- **Group / version:** `dev.payspring` / `0.1.0-SNAPSHOT`. Base package
  `dev.payspring`. (Scaffold sample code under `io.paystarter` is migrated to
  `dev.payspring.demo`.)
- **Autoconfiguration** is registered in
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.
  `pay-core` beans are declared explicitly in autoconfig classes — no component
  scan reaches `dev.payspring.core` from a host app's base package.
- **Public API:** every public class/interface carries Javadoc stating purpose and
  extension points. README code samples are compiled and executed in tests so
  docs cannot drift.
- **Config:** every property namespace has a `@ConfigurationProperties` class with
  Bean Validation. Invalid combinations (e.g. Stripe enabled, no API key) fail
  fast at startup with an actionable message, never a silent NPE.
- **Webhooks:** the raw request body is never re-serialized before signature
  verification. The endpoint is idempotent, keyed on the processor event id.
- **No stubs:** shipped code contains no `// TODO`, no `@Disabled` tests, no
  mocked-out branches. A feature is either complete or listed under Out of Scope.

## Resolved SPEC open decisions
1. **Multi-tenant billing:** ship `PayTeam` / `PayTeamMembership` entities in
   `1.0`. The polymorphic `ownerType`/`ownerId` design already supports team
   billing; the entities are provided but not forced on consumers.
2. **Session vs remember-me:** plain session cookies by default. Remember-me is
   wired but inert unless `spring.security.remember-me.key` is configured.
3. **Publishing:** GitHub Packages for the `0.1.x` line; Maven Central (Sonatype
   namespace + GPG signing) is the documented `1.0.0` path.
4. **Minimum Spring Boot:** 3.3.x only. No 3.2.x compatibility shims.

## Testing & CI
- Coverage: >80% line coverage enforced on `pay-core`, `pay-stripe`, `pay-auth`.
- Integration tests use real dependencies: Testcontainers PostgreSQL (real Flyway
  run, real JPA), WireMock-replayed Stripe fixtures, a stub Authorization Server
  for OAuth2.
- CI (GitHub Actions, JDK 21): `build`, `test` (Docker service for
  Testcontainers), `publish` (tag-triggered). PR builds without secrets replay
  fixtures instead of calling Stripe.

## OpenSpec workflow
In-flight work lives in `openspec/changes/<id>/`. Run `openspec validate --strict`
before requesting review. `openspec/specs/` describes deployed behaviour and is
currently empty — the repository is a scaffold, so every capability below is an
open change.
