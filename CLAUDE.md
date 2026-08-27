# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## What this repo is

`spring-boot-starter-pay` is a processor-agnostic **payments** starter for Spring Boot
(the Rails *Pay* gem, ported), plus a fully independent **auth** starter (password +
OAuth2 social login) and an optional **admin UI**. The three are composable but not
coupled — any one can be dropped without breaking the others.

The repository is currently a **scaffold**: entities, the processor SPI, the Stripe
adapter, autoconfiguration, and the auth flows exist only partially. The complete v1
is defined by, in priority order:

1. `openspec/` — the implementation contract (see **OpenSpec workflow** below). This
   is what you build against.
2. `spring-boot-starter-pay-SPEC.md` — the original prose spec `openspec/` decomposes.
3. `README.md` — the consumer-facing pitch.

Do not start writing feature code without reading the relevant `openspec/changes/<id>/`.

## OpenSpec workflow

`openspec/` is the source of truth for *what to build and in what order*.

- **Read first:** `openspec/project.md` (tech stack, conventions, resolved
  decisions), then `openspec/changes/README.md` (the ordered 14-change pipeline and
  dependency graph), then the specific `openspec/changes/<id>/` you're implementing.
- **Each change folder** has `proposal.md` (why/what), `tasks.md` (the implementation
  checklist — work strictly from this, tick boxes as you land them), optional
  `design.md` (decisions + rationale), and `specs/<capability>/spec.md` (delta
  requirements = the acceptance criteria).
- **Validate:** `openspec validate --all --strict` must stay green. All 14 changes
  currently pass.
- **Order matters:** `bootstrap-build-toolchain` first. Then the payments track
  (`add-payments-core` → `add-payment-processor-registry` → `add-payments-stripe` →
  `add-fake-processor` → `add-payments-autoconfigure` → `add-webhook-state-sync` →
  `add-stripe-checkout-and-portal` → `add-billing-notifications`) and the auth track
  (`add-auth` → `add-auth-autoconfigure`) can run in parallel. `add-admin-ui`,
  `add-samples-demo-app`, `add-ci-and-publishing` come last.
- **Never edit `openspec/specs/` by hand.** It is empty now and is populated only by
  `openspec archive <id>` after a change ships.
- `openspec/PAY-PARITY-ASSESSMENT.md` records why each capability exists (Pay-gem
  parity review) and which change delivers it.

CLI: `npm install -g @fission-ai/openspec@latest` (Node ≥ 20.19). `openspec list`,
`openspec show <id>`, `openspec validate --strict`, `openspec archive <id>`.

## Build & test

**Toolchain:** Java 21 (LTS), Gradle 8.14.3, Spring Boot 3.3.4 (pinned to the SPEC;
EOL, bump deferred to post-1.0), `stripe-java` 33.x via an injected `StripeClient`.
The Gradle wrapper does not exist yet — it is added by `bootstrap-build-toolchain`,
which also pins a Java 21 toolchain and bumps `io.spring.dependency-management` to
1.1.7. Until then, use a locally installed Gradle 8.14.x. All commands below assume
the wrapper once it exists.

**Coordinates:** group `dev.payspring`, repo `github.com/CarlNaddy/spring-boot-starter-pay`,
Apache-2.0, published to GitHub Packages for `0.1.x`.

```bash
./gradlew build                        # compile + test + assemble every module
./gradlew :pay-core:build              # one module
./gradlew :pay-core:test --tests 'dev.payspring.core.model.MoneyTest'   # one test class
./gradlew :pay-stripe:test --tests '*StripeProcessorTest.refundsPartially'  # one method
./gradlew publishToMavenLocal          # after bootstrap: sources + javadoc jars
openspec validate --all --strict       # spec structure check
```

- **Integration tests need Docker** (Testcontainers PostgreSQL for the
  autoconfigure/auth/admin modules).
- **`pay-stripe` tests** run offline against WireMock fixtures. A live smoke test
  runs only when `STRIPE_TEST_API_KEY` is set (it is skipped, never disabled,
  otherwise).
- Coverage gate: 80% line coverage on `pay-core`, `pay-stripe`, `pay-auth`
  (enforced by JaCoCo once `bootstrap-build-toolchain` lands).

## Module architecture

```
pay-core                interfaces, JPA entities, events, PaymentProcessorRegistry,
                        FakePaymentProcessor, WebhookIdempotencyGuard,
                        PayStateSynchronizer, PayEventDispatcher — NO Spring Boot dep
  pay-mail              PayEmailSender abstraction + SMTP/logging impls + templates
  pay-stripe            StripeProcessor + StripeSyncMapper (only place com.stripe.* lives)
  pay-autoconfigure     @AutoConfiguration, PayProperties, webhook endpoint, state
                        sync wiring, billing-email listeners, metrics, health
    pay-starter         dependency aggregator apps depend on for payments
pay-auth                PayUser, UserDetailsService, OAuth2UserService, register/verify/
                        reset/lockout — session-based, NO Spring Boot autoconfigure dep
  pay-auth-autoconfigure  SecurityFilterChain defaults, mail wiring, PayCustomer bridge
pay-admin               server-rendered Thymeleaf admin UI + audit log
  pay-admin-autoconfigure  mounts the UI, path-scoped SecurityFilterChain, opt-in
samples/demo-app        runnable end-to-end example (never published)
```

`pay-mail`, `pay-admin`, `pay-admin-autoconfigure` are registered by
`bootstrap-build-toolchain` but filled in by later changes. Group/version:
`dev.payspring` / `0.1.0-SNAPSHOT`. (Scaffold sample code under `io.paystarter` is
migrated to `dev.payspring.demo`.)

### Non-negotiable boundaries

- **`pay-core` never depends on Spring Boot** — only `spring-context`,
  `spring-data-jpa`, `jakarta.persistence`, `jakarta.validation`, `slf4j`.
- **Consuming application code depends only on `dev.payspring.*` types — never
  `com.stripe.*`.** Vendor SDK types are confined to `pay-stripe`.
- **`pay-mail`** must not depend on either starter or on Spring Boot autoconfigure
  (it is shared by `pay-auth` and `pay-autoconfigure`).
- **`pay-admin` must not depend on `pay-auth`** — admin access is a configurable
  Spring Security authority (`pay.admin.required-authority`, default `ROLE_PAY_ADMIN`),
  so the UI works with any auth mechanism.

### How the pieces talk

- **Processor SPI + registry.** `PaymentProcessor` (in `pay-core`) is the single
  interface app code and adapters share. `PaymentProcessorRegistry` keys processors
  by `name()` ("stripe", "fake", …); operations on an existing `PayCustomer` use
  `customer.processor`, new customers use the configured default. Adding a processor
  later is non-breaking.
- **Persistence contract.** Every mutating SPI call (`charge`, `subscribe`, `refund`,
  `swapPlan`, `resume`, `pause`, `createSetupIntent`, …) upserts its entity through
  the `pay-core` repositories and returns the managed instance. Callers never `save()`.
- **Webhook flow** (`POST ${pay.webhook-path}/{processor}`): registry routes by name
  → verify signature against the **raw, unmodified body** → idempotency guard
  (`409` on replay) → `PayStateSynchronizer` upserts local rows from processor state
  → `PayEventDispatcher` publishes a `PayRawWebhookEvent` plus one typed event.
  Response is `200` even if a domain `@EventListener` throws (logged); `500` only when
  verification/sync/processing itself fails, so the provider retries.
- **`StripeSyncMapper`** is the one Stripe-object → `pay-core`-entity mapping, used
  by both the mutating SPI methods and the webhook sync path — never duplicate it.
  The Stripe adapter holds an injected `StripeClient` (no static `Stripe.apiKey`).
- **`PayPrice`** is a local cache of synced price amount/interval/product, written
  by `syncPrice`; price display and the admin MRR figure read from it, not the
  processor.
- **Event model for consumers:** `@EventListener` on `PayChargeEvent`,
  `PaySubscriptionEvent`, `PayInvoiceEvent`, `PayPaymentMethodEvent`, or
  `PayRawWebhookEvent`. No vendor types leak.
- **Autoconfiguration** is registered in
  `META-INF/spring/org.springframework.boot.autoconfigure.AutoConfiguration.imports`.
  `pay-core` beans are declared **explicitly** in `@AutoConfiguration` classes — no
  component scan reaches `dev.payspring.core` from a host app's base package.
- **Flyway migrations** ship in-jar under `db/migration/pay` (payments),
  `db/migration/pay_auth` (auth), `db/migration/pay_admin` (admin audit). The host
  app must add each path to `spring.flyway.locations`.
- **OAuth2 is login/client only** (Google/GitHub/OIDC) — no self-hosted authorization
  server in v1.

## Conventions

Full list in `openspec/project.md`. The ones that bite if ignored:

- **No stubs in shipped code** — no `// TODO`, no `@Disabled` tests, no mocked
  branches. A feature is complete or it is an explicit Non-Goal.
- **Javadoc on every public class/interface** stating purpose and extension points —
  this is a library; consumers read the Javadoc.
- **Fail fast on config** — invalid property combinations throw at startup with an
  actionable message (`@Validated` + a `@PostConstruct`/`InitializingBean` check),
  never a silent NPE at first use.
- **No native string-concatenated SQL** anywhere — parameterized JPQL/queries only.
- **README code samples are compiled and run in a test** (`add-samples-demo-app`), so
  docs cannot drift.

## Resolved decisions (do not relitigate)

Recorded in `openspec/project.md` → "Resolved decisions". Highlights: webhook→local
sync is IN; the SPI persists every operation; Checkout Sessions + Billing Portal are
in the SPI; billing emails are toggleable via `pay.mail.*`; `FakePaymentProcessor`
ships in `pay-core`; `PaymentProcessorRegistry` is designed now (Stripe + Fake
implementations); admin UI is IN as its own modules; OAuth2 = login only; publish to
GitHub Packages for `0.1.x`. Non-Goals: additional processors, PDF receipts, Stripe
Connect, metered billing, multi-currency conversion, OAuth2 authorization server.

## Git

Two commits on `main` hold the full `openspec/` scaffold; branch `docs/openspec-cli-note`
carries a follow-up doc note. Branch off `main` for new work; commit only when asked.
