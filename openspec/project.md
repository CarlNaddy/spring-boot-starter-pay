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

## Coordinates
- **Group / version:** `dev.payspring` / `0.1.0-SNAPSHOT`
- **Repository:** `github.com/CarlNaddy/spring-boot-starter-pay`
- **License:** Apache-2.0 (`LICENSE` at the repo root; every source file carries
  the standard short header)
- **Author (POM `<developers>`):** Carl Naddy &lt;nadobnykh@gmail.com&gt;
- **Distribution:** GitHub Packages
  (`maven.pkg.github.com/CarlNaddy/spring-boot-starter-pay`) for the `0.1.x` line;
  Maven Central documented as the `1.0.0` path.

## Tech Stack
- **Language:** Java 21 (LTS). Source and bytecode level `21`; a pinned Gradle
  **toolchain** builds against 21 regardless of the JDK on `PATH`.
- **Build:** Gradle **8.14.3** via the committed wrapper. Multi-project build,
  `java-library` for every module. `io.spring.dependency-management` (1.1.7)
  imports the `spring-boot-dependencies:3.3.4` BOM for version alignment.
- **Framework:** Spring Boot **3.3.4** (baseline; 3.2.x is explicitly *not*
  supported). Spring Framework 6.1, Spring Security 6.3, Spring Data JPA.
  *Note:* the 3.3.x line reached OSS end-of-life in 2026 — pinning it is a
  deliberate decision to track the SPEC verbatim for `1.0`; a framework bump is
  the first item for the next milestone.
- **Persistence:** JPA / Hibernate 6.5, PostgreSQL only (JSON columns use
  `jsonb`), Flyway. Migrations ship in-jar under `db/migration/pay` (payments),
  `db/migration/pay_auth` (auth), `db/migration/pay_admin` (admin audit).
- **Entity ids:** UUID, generated with Hibernate `@UuidGenerator(style = TIME)`
  (UUIDv7) for index locality.
- **Payments SDK:** `com.stripe:stripe-java` **33.x**, confined to `pay-stripe`,
  used via an injected `StripeClient` instance (no static `Stripe.apiKey`).
- **Observability:** Micrometer + Spring Boot Actuator.
- **Testing:** JUnit 5, AssertJ, Testcontainers (PostgreSQL), WireMock (Stripe
  fixture replay), `spring-security-test`.
- **Lombok:** available (`compileOnly` + annotation processor) but used sparingly;
  entities keep hand-written accessors.

## Toolchain decision — why these versions
- **Java 21 (LTS)** — mandated by the SPEC, matches the Spring Boot 3.3.x
  baseline, broadest tooling/Testcontainers coverage, and the scaffold already
  relies on 21-only features (pattern `switch`). Java 25 is not adopted: the
  pinned Spring Boot 3.3.4 line is not validated against it.
- **Gradle 8.14.3** — the newest release the Spring Boot 3.3.4 Gradle plugin and
  `io.spring.dependency-management` are validated against. Gradle 9.x is deferred
  to the framework bump. (Local `.gradle` caches for 8.9 / 8.14 / 9.2 are ad-hoc
  developer runs and are not authoritative — the wrapper is.)
- **stripe-java 33.x** — current and supported; has no Spring dependency, so it
  drops onto Spring Boot 3.3.4 / Java 21 cleanly. Used via `StripeClient`
  (instance API) rather than the SPEC's static `Stripe.apiKey` style, so there is
  no global mutable SDK state to isolate in tests or multi-account setups.

## Module layout
```
pay-core                 interfaces, JPA entities, domain events, PaymentProcessorRegistry,
                         FakePaymentProcessor; NO Spring Boot dep
  pay-mail               PayEmailSender abstraction + SMTP/logging impls + template rendering
  pay-stripe             StripeProcessor implements PaymentProcessor
  pay-autoconfigure      @AutoConfiguration, PayProperties, webhook endpoint, processor-state
                         sync, billing-email listeners, metrics, health
    pay-starter          dependency aggregator that consuming apps depend on
pay-auth                 PayUser, UserDetailsService, OAuth2UserService, registration/verify/reset/lockout
  pay-auth-autoconfigure SecurityFilterChain defaults, mail autoconfig, PayCustomer bridge
pay-admin                Thymeleaf admin UI: browse every entity + refund / subscription /
                         webhook-retry actions
  pay-admin-autoconfigure mounts the UI at a configurable path, authority-guarded, opt-in
samples/demo-app         runnable end-to-end example (NOT published)
```
Hard rules:
- `pay-core` must never depend on Spring Boot (only `spring-context`,
  `spring-data-jpa`, `jakarta.persistence`, `jakarta.validation`, `slf4j`).
- `pay-mail` is depended on by both `pay-auth` and `pay-autoconfigure`; it must
  not depend on either, nor bring a Spring Boot dependency onto its consumers'
  compile classpath. Its own `@AutoConfiguration` class uses `compileOnly`
  `spring-boot-autoconfigure` (not transitive in Gradle); the host app provides
  it at runtime via its Boot starter.
- `pay-admin` depends on `pay-core` / `pay-autoconfigure` read models but **not**
  on `pay-auth` — admin access is a configurable Spring Security authority, so the
  UI works with any auth mechanism.
- Consuming application code depends only on `dev.payspring.core.*` /
  `dev.payspring.auth.*` types — never on `com.stripe.*`.
- The starters are composable but not coupled: removing any of the auth, admin,
  or payments jars leaves the rest fully functional.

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

## Resolved decisions

### From the SPEC's open questions
1. **Multi-tenant billing:** ship `PayTeam` / `PayTeamMembership` entities in
   `1.0`. The polymorphic `ownerType`/`ownerId` design already supports team
   billing; the entities are provided but not forced on consumers.
2. **Session vs remember-me:** plain session cookies by default. Remember-me is
   the **hash-based** variant (no persistent-token table), wired but inert unless
   `spring.security.remember-me.key` is configured.
3. **Publishing:** GitHub Packages
   (`maven.pkg.github.com/CarlNaddy/spring-boot-starter-pay`) for the `0.1.x`
   line; Maven Central (Sonatype namespace + GPG signing) is the documented
   `1.0.0` path.
4. **Minimum Spring Boot:** 3.3.4 exactly, as the SPEC states. No 3.2.x shims; a
   framework bump is deferred to the post-`1.0` milestone (3.3.x is EOL).

### From the Pay-parity review (`PAY-PARITY-ASSESSMENT.md`)
5. **Webhook → local state sync:** IN. Webhooks upsert `PayCharge` /
   `PaySubscription` / `PayInvoice` / `PayPaymentMethod` from processor data
   (Pay's `*.sync` pattern). After the first write, the processor is the source
   of truth for state. Each synced entity carries a `lastEventAt` marker so
   out-of-order deliveries are dropped.
6. **Persistence ownership:** the SPI persists. `charge`, `subscribe`, `refund`,
   `createSetupIntent` upsert and return the managed entity, exactly as
   `createCustomer` already does. Every operation leaves a local row.
7. **Checkout + Billing Portal:** IN. `createCheckoutSession(mode)` and
   `createBillingPortalSession(returnUrl)` on the SPI.
8. **Billing emails:** IN, each individually toggleable — receipt, refund,
   payment-action-required, subscription-trial-will-end, subscription-renewal.
   Driven by domain-event listeners in `pay-autoconfigure`, sent via `pay-mail`.
9. **FakePaymentProcessor:** IN. Ships in `pay-core`; autoconfigured when
   `pay.default-processor=fake` (or no other processor bean exists). No network;
   drives the full lifecycle locally so downstream apps can test.
10. **Multi-processor:** `PaymentProcessorRegistry` designed now (keyed on
    `PaymentProcessor.name()`). Stripe + Fake ship. Webhook routing is by URL
    path segment; per-customer selection is `PayCustomer.processor`. Adding
    Paddle/Braintree later is non-breaking.
11. **Subscription operations:** add `resume`, `pause` / `unpause`, quantity
    change, and an `onGracePeriod()` helper for Pay parity.
12. **Admin UI:** IN. Server-rendered Thymeleaf, own `pay-admin` /
    `pay-admin-autoconfigure` modules, opt-in dependency, guarded by
    `pay.admin.required-authority` (default `ROLE_PAY_ADMIN`), no `pay-auth`
    dependency. v1 actions: refunds, subscription management (cancel/swap/
    resume/pause), webhook retry. All admin mutations write a
    `pay_admin_audit_log` row.
13. **OAuth2:** login only — password auth plus social sign-in via **both**
    Spring Security's OIDC path (Google, generic OIDC) and the OAuth2 path
    (GitHub, which needs a `/user/emails` call for the verified address). No
    self-hosted authorization server in `1.0`.

### From the pre-implementation review (2026-08)
14. **`stripe-java` 33.x** via an injected `StripeClient` instance, not the
    SPEC's static `Stripe.apiKey` / `Customer.create(...)` style.
15. **`PayPrice` entity** added to `pay-core`: a local cache of synced price
    amount / interval / product, written by `syncPrice`, so price display and the
    admin dashboard's approximate MRR have a data source without re-calling the
    processor.
16. **Entity ids:** UUIDv7 via `@UuidGenerator(style = TIME)`.

## Non-Goals for 1.0
Tracked, deliberately excluded (revisit post-1.0):
- Additional processors (Paddle, Braintree, PayPal, Lemon Squeezy) — the registry
  supports them; none are implemented.
- PDF receipts / invoices.
- Stripe Connect / marketplace / application fees.
- Usage-based / metered billing.
- Multi-currency **conversion** (multi-currency storage is supported).
- Self-hosted OAuth2 authorization server / JWT resource-server mode.
- Custom SCA / 3-D Secure UI (delegated to Stripe Checkout / PaymentElement).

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

CLI: `npm install -g @fission-ai/openspec@latest` (requires Node.js ≥ 20.19).
Common commands: `openspec list`, `openspec show <id>`, `openspec validate --strict`,
`openspec archive <id>`. `openspec init` / `openspec update` (re)generate
`openspec/AGENTS.md` for your AI tool — treat that file as tool-managed and keep
project context here in `project.md`.

Build, test, and single-test commands, plus the architectural boundaries that must
hold while implementing any change, live in `/CLAUDE.md` at the repo root. Keep the
two in sync: conventions and decisions are authored here; `/CLAUDE.md` points back.
