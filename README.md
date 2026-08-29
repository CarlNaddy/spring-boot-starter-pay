# spring-boot-starter-pay

[![build](https://github.com/CarlNaddy/spring-boot-starter-pay/actions/workflows/build.yml/badge.svg)](https://github.com/CarlNaddy/spring-boot-starter-pay/actions/workflows/build.yml)
[![coverage](https://img.shields.io/badge/coverage-JaCoCo%20artifact-informational)](https://github.com/CarlNaddy/spring-boot-starter-pay/actions/workflows/build.yml)
[![license](https://img.shields.io/badge/license-Apache--2.0-blue.svg)](LICENSE)

A Spring Boot equivalent of Ruby on Rails' [Pay](https://github.com/pay-rails/pay) gem:
a processor-agnostic payments layer, plus an optional, separate auth starter with
password login and OAuth2 social sign-in, and an optional server-rendered admin UI.

Three independent pieces, composable but not coupled:

| Module | What it gives you |
|---|---|
| `pay-starter` | `PayCustomer` / `PayCharge` / `PaySubscription` / `PayPaymentMethod` JPA entities, a `PaymentProcessor` interface, a `PaymentProcessorRegistry`, a Stripe adapter, a bundled `FakePaymentProcessor`, a pre-wired `/pay/webhooks/{processor}` endpoint that verifies signatures and syncs local rows, and normalized `ApplicationEvent`s for charge/subscription/invoice/payment-method changes. Hosted Stripe Checkout + Billing Portal are part of the SPI. |
| `pay-auth-autoconfigure` + `pay-auth` | `PayUser` entity, password registration/login, email verification, password reset, account lockout, Google/GitHub/OIDC OAuth2 login, and (if `pay-starter` is also on the classpath) auto-creation of a `PayCustomer` per new user. Session-based; bring your own user model instead if you prefer — `pay-starter` never requires it. |
| `pay-admin-autoconfigure` + `pay-admin` | Opt-in Thymeleaf admin UI (customers, subscriptions, charges, MRR, audit log) mounted at `/pay/admin`, behind a path-scoped Spring Security chain. Works with any auth mechanism — access is a configurable authority, not a dependency on `pay-auth`. |

## Try it in two minutes

The `samples/demo-app` module runs the whole journey —
**register → verify → login → subscribe → swap plan → cancel → webhook events → admin UI** —
with **no Stripe account and no credentials**, using the bundled `FakePaymentProcessor`.

The only prerequisite is a PostgreSQL (Flyway migrations + JPA; there is no embedded
DB on the app runtime).

```bash
# 1. a throwaway Postgres
docker run --rm -e POSTGRES_DB=demo -e POSTGRES_USER=demo \
  -e POSTGRES_PASSWORD=demo -p 5432:5432 postgres:16

# 2. the app, credential-free profile (add ",local" for DEBUG logging)
./gradlew :samples:demo-app:bootRun --args='--spring.profiles.active=demo-fake'
```

Then open <http://localhost:8080> and walk through it:

| Step | Do this | What the starter does |
|---|---|---|
| 1 | `/register` — sign up with any email | `pay-auth` saves a `PayUser`; the bridge bean auto-creates a `PayCustomer` |
| 2 | **read the app log** — the verification link is printed there (no SMTP configured, so `LoggingPayEmailSender` is used) | email-verification flow |
| 3 | open the link, then log in at `/login` | session auth |
| 4 | `/billing` → **Subscribe** to a plan | `PaymentProcessor.subscribe(...)`; `FakePaymentProcessor` drives the lifecycle and persists a `PaySubscription` |
| 5 | **Swap plan** / **Cancel**, or use the **Checkout** / **Billing Portal** buttons (stub pages under the fake processor) | `swapPlan` / `cancel` / `createCheckoutSession` / `createBillingPortalSession` SPI calls; a demo `@EventListener` logs the normalized `PaySubscriptionEvent` — no Stripe types in sight |
| 6 | log in as `admin@example.com` / `demo-admin-password`, open `/pay/admin` | the `pay-admin` UI + audit log |

Prefer it headless? The same path runs as a test:

```bash
./gradlew :samples:demo-app:test --tests '*DemoJourneyIntegrationTest'
```

### Testing against a real Stripe test account

Everything runs in Stripe **test mode** — you just feed the sample `sk_test_…`
keys and drop the `demo-fake` profile. With `pay-stripe` on the classpath and no
`demo-fake`, the Stripe processor is the only one registered and becomes the
default automatically.

1. **Create test prices.** Stripe Dashboard → toggle **Test mode** → Products → add
   a product with one or two recurring prices. Copy the `price_…` id(s).
2. **Forward webhooks with the Stripe CLI:**
   ```bash
   stripe login
   stripe listen --forward-to localhost:8080/pay/webhooks/stripe
   # prints:  Ready! Your webhook signing secret is whsec_xxxx
   ```
3. **Put your keys in `samples/demo-app/.env`.** Copy the template and fill it in —
   `.env` is git-ignored and is read only when the `local` profile is active:

   ```bash
   cp samples/demo-app/.env.example samples/demo-app/.env
   ```
   ```properties
   # samples/demo-app/.env   (Java-properties format: KEY=VALUE, no export, no quotes)
   STRIPE_API_KEY=sk_test_xxxx
   STRIPE_WEBHOOK_SECRET=whsec_xxxx      # from `stripe listen`
   DEMO_PRICE_ID=price_xxxx
   ```
   The `local` profile imports this file via `spring.config.import`, so
   placeholders like `${STRIPE_API_KEY}` in `application.yml` resolve straight
   from it — nothing needs to be exported.

4. **Run the sample** (Postgres still required — same `docker run … postgres:16` as
   above):

   ```bash
   ./gradlew :samples:demo-app:bootRun --args='--spring.profiles.active=local'
   ```
   `local` pulls in the `.env` import plus DEBUG logging; the default
   `application.yml` already enables Stripe.

   <sub>Rather use real environment variables than a file? Set them in the shell
   first (`export FOO=bar` / `$env:FOO = "bar"`), then run `./gradlew --stop`
   before `bootRun` so the forked JVM inherits them — a daemon started earlier
   won't have them.</sub>

5. Register → verify → login, then on `/billing` use **"Subscribe with Checkout"**
   for a real redirect to Stripe Checkout. Test card `4242 4242 4242 4242`, any
   future expiry / CVC / postal code (SCA card: `4000 0025 0000 3155`).
   `stripe listen` shows the events arriving; the app log shows the local rows
   being synced and the normalized `PaySubscriptionEvent` firing; `/pay/admin`
   then shows the customer, subscription, and MRR.

**Two caveats for the real-Stripe path:**

- The direct-SPI buttons ("Subscribe to Standard/Pro", "Swap to Pro") send the
  placeholder ids `price_standard` / `price_pro` — compile-time constants in
  `samples/demo-app/.../DemoBillingService.java` — which don't exist in your
  account, so Stripe returns *"No such price"*. Edit those constants to your real
  `price_…` ids to exercise the direct `subscribe` / `swapPlan` SPI. The
  Checkout / Portal buttons are config-driven (`DEMO_PRICE_ID`) and need no code
  change.
- **"Manage billing (Portal)"** requires activating the Customer Portal once in the
  test dashboard (Settings → Billing → Customer portal), or
  `createBillingPortalSession` returns `400`.

### Troubleshooting

**`BeanCreationException` … `pay-dev.payspring.autoconfigure.PayProperties: Invocation of init method failed`**
on startup — `PayProperties.validate()` is failing fast. `pay.stripe.enabled`
defaults to `true`, so you started the sample without the `demo-fake` profile
**and** without Stripe credentials on the process. Scroll up for the exact line:

- `pay.stripe.api-key must be set …` → add `--spring.profiles.active=demo-fake`
  for a credential-free run, or set `STRIPE_API_KEY` in `samples/demo-app/.env`
  (see above).
- `pay.stripe.webhook-secret must be set …` → set `STRIPE_WEBHOOK_SECRET` in
  `.env`, or add `pay.auto-webhook-endpoint=false` to run without the webhook
  endpoint.

If the values are in `.env` but still not picked up: the `local` profile must be
active (`--spring.profiles.active=local`), the file must sit in `samples/demo-app/`
(the `bootRun` working directory), and each line must be plain `KEY=VALUE` with no
`export` and no surrounding quotes. If you used real environment variables
instead, run `./gradlew --stop` — a daemon started before they were set won't see
them.

## Why split payments from auth

Pay and Devise are separate gems in Rails for a reason: plenty of apps already have
their own user model or auth provider and only want the billing piece. Pulling in
`pay-starter` alone gets you payments with zero opinions about how you authenticate
users -- you just supply an `ownerType`/`ownerId` pair (works with UUIDs, longs,
whatever your `User` PK is).

## Module graph

```
pay-core                  <- interfaces + JPA entities, zero Spring Boot dependency
  |                          PaymentProcessorRegistry, FakePaymentProcessor,
  |                          webhook idempotency guard, state synchronizer
  +-- pay-stripe           <- StripeProcessor implements PaymentProcessor
  |                          (the only module that touches com.stripe.*)
  +-- pay-mail             <- PayEmailSender + SMTP / logging impls + templates
  +-- pay-autoconfigure    <- @AutoConfiguration, PayProperties, webhook controller,
        |                      state-sync wiring, billing-email listeners, metrics
        +-- pay-starter    <- the POM apps actually depend on

pay-auth                   <- PayUser entity, UserDetailsService, OAuth2UserService
  |
  +-- pay-auth-autoconfigure  <- SecurityFilterChain defaults, registration endpoint,
                                 optional bridge bean that creates a PayCustomer
                                 on new-user registration if pay-core is present

pay-admin                  <- server-rendered Thymeleaf admin UI + audit log
  |
  +-- pay-admin-autoconfigure <- mounts the UI, path-scoped SecurityFilterChain, opt-in
```

## Installation

The `0.1.x` line is published to **GitHub Packages**, which requires an
authenticated repository even for public artifacts. Put a token with the
`read:packages` scope in `~/.gradle/gradle.properties`:

```properties
gpr.user=YOUR_GITHUB_USERNAME
gpr.key=YOUR_GITHUB_TOKEN_WITH_read:packages
```

```kotlin
repositories {
    mavenCentral()
    maven {
        url = uri("https://maven.pkg.github.com/CarlNaddy/spring-boot-starter-pay")
        credentials {
            username = providers.gradleProperty("gpr.user").orNull ?: System.getenv("GITHUB_ACTOR")
            password = providers.gradleProperty("gpr.key").orNull ?: System.getenv("GITHUB_TOKEN")
        }
    }
}
```

Full consumer setup (including Maven) and the release process are in
[`PUBLISHING.md`](PUBLISHING.md). Maven Central is the documented `1.0.0` target.

## Quick start

```kotlin
dependencies {
    implementation("dev.payspring:pay-starter:0.1.0")
    implementation("dev.payspring:pay-auth-autoconfigure:0.1.0")  // optional
    implementation("dev.payspring:pay-admin-autoconfigure:0.1.0") // optional
}
```

```yaml
pay:
  stripe:
    api-key: ${STRIPE_API_KEY}
    webhook-secret: ${STRIPE_WEBHOOK_SECRET}
  auth:
    require-email-verification: true

spring:
  # migrations ship in-jar; the host app opts into each path it uses
  flyway:
    locations: classpath:db/migration/pay,classpath:db/migration/pay_auth,classpath:db/migration/pay_admin
  security:
    oauth2:
      client:
        registration:
          google:
            client-id: ${GOOGLE_CLIENT_ID}
            client-secret: ${GOOGLE_CLIENT_SECRET}
```

That's the whole setup. See `samples/demo-app` for a runnable example, including
an `@EventListener` reacting to billing webhooks with no Stripe types in sight.

## Subscribing a customer

```java
@Service
class BillingService {
    private final PaymentProcessor processor; // Spring injects the configured one
    private final PayCustomerRepository customers;

    PaySubscription subscribeUserToPro(User user) {
        PayCustomer customer = customers
            .findByOwnerTypeAndOwnerIdAndProcessor("User", user.getId().toString(), processor.name())
            .orElseGet(() -> processor.createCustomer(
                new CustomerParams("User", user.getId().toString(), user.getEmail(), null)));

        return processor.subscribe(customer,
            new SubscriptionParams("default", "price_pro_monthly"));
    }
}
```

Every mutating SPI call (`charge`, `subscribe`, `refund`, `swapPlan`, `resume`,
`pause`, `createSetupIntent`, `createCheckoutSession`, …) upserts its entity through
the `pay-core` repositories and hands back the managed instance — callers never
`save()`.

## Reacting to webhooks

Nothing to wire up -- `POST /pay/webhooks/stripe` is registered automatically,
verifies the Stripe signature against the raw request body, guards against replays,
syncs the affected local rows, and republishes a normalized event:

```java
@EventListener
void onSubscriptionCanceled(PaySubscriptionEvent event) {
    if (event.type() == PayWebhookEvent.Type.SUBSCRIPTION_CANCELED) {
        // downgrade access
    }
}
```

Listen on `PayChargeEvent`, `PaySubscriptionEvent`, `PayInvoiceEvent`,
`PayPaymentMethodEvent`, or the catch-all `PayRawWebhookEvent`. A listener that
throws is logged and the endpoint still returns `200`; only a verification/sync
failure returns `500` so the provider retries.

Point Stripe at the endpoint with the CLI while developing:

```bash
stripe listen --forward-to localhost:8080/pay/webhooks/stripe
```

## Configuration reference

All keys are optional unless noted; defaults shown.

### `pay.*` (payments — `pay-autoconfigure`)

| Key | Default | Notes |
|---|---|---|
| `pay.business-name` | — | shown in billing emails |
| `pay.default-processor` | — | required only if more than one processor is registered |
| `pay.auto-webhook-endpoint` | `true` | register `POST ${pay.webhook-path}/{processor}` |
| `pay.webhook-path` | `/pay/webhooks` | base path of the webhook controller |
| `pay.metrics.enabled` | `true` | Micrometer billing metrics when Micrometer is present |
| `pay.stripe.enabled` | `true` | wire the Stripe processor when `pay-stripe` is on the classpath |
| `pay.stripe.api-key` | — | **required** when `pay.stripe.enabled` (fails fast at startup otherwise) |
| `pay.stripe.webhook-secret` | — | **required** when the webhook endpoint is enabled for Stripe |
| `pay.stripe.connect-timeout` | `5s` | |
| `pay.stripe.read-timeout` | `10s` | |
| `pay.checkout.default-success-url` | — | fallback when a Checkout call passes none |
| `pay.checkout.default-cancel-url` | — | |
| `pay.checkout.default-portal-return-url` | — | |

### `pay.auth.*` (auth — `pay-auth-autoconfigure`)

| Key | Default | Notes |
|---|---|---|
| `pay.auth.auto-security-config` | `true` | set `false` to supply your own `SecurityFilterChain` |
| `pay.auth.public-paths` | `/login/**, /oauth2/**, /error` | added to the built-in auth endpoints |
| `pay.auth.require-email-verification` | `true` | block password login until verified |
| `pay.auth.base-url` | `http://localhost:8080` | used to build email action links |
| `pay.auth.min-password-length` | `12` | |
| `pay.auth.post-verification-redirect` | `/` | |
| `pay.auth.email-verification-token-ttl` | `24h` | |
| `pay.auth.password-reset-token-ttl` | `30m` | |
| `pay.auth.resend-cooldown` | `60s` | min gap between verification-email resends |
| `pay.auth.lockout.max-attempts` | `5` | consecutive bad-credential failures before lock |
| `pay.auth.lockout.lockout-duration` | `15m` | |

### `pay.admin.*` (admin UI — `pay-admin-autoconfigure`)

| Key | Default | Notes |
|---|---|---|
| `pay.admin.enabled` | `true` | master switch for the UI + its security chain |
| `pay.admin.path` | `/pay/admin` | must start with `/`, must not end with one |
| `pay.admin.required-authority` | `ROLE_PAY_ADMIN` | matched with or without the `ROLE_` prefix |
| `pay.admin.read-only` | `false` | when true, mutating actions return `403` and their controls are hidden |
| `pay.admin.page-size` | `25` | rows per list page (1–500) |

### `pay.mail.*` (billing emails — `pay-mail` via `pay-autoconfigure`)

| Key | Default | Notes |
|---|---|---|
| `pay.mail.enabled` | `true` | master kill switch for every billing email |
| `pay.mail.from` | — | falls back to `spring.mail.username` |
| `pay.mail.receipt.enabled` | `true` | |
| `pay.mail.refund.enabled` | `true` | |
| `pay.mail.payment-action-required.enabled` | `true` | |
| `pay.mail.trial-will-end.enabled` | `true` | |
| `pay.mail.renewal.enabled` | `false` | subscription-renewal notice, off by default |

With no `spring.mail.host` configured, `pay-mail` uses a logging sender that writes
each message to the application log — handy in development.

## What's implemented in 0.1

- [x] `PaymentProcessor` SPI + `PaymentProcessorRegistry` (keyed by `name()`)
- [x] `PayCustomer` / `PayCharge` / `PaySubscription` / `PayPaymentMethod` / `PayPrice` entities
- [x] Stripe adapter (injected `StripeClient`, no static `Stripe.apiKey`): create customer,
      one-time charge, refund, subscribe, cancel, resume, pause, plan swap, setup intents
- [x] Hosted **Stripe Checkout Session** + **Billing Portal** in the SPI
- [x] Bundled `FakePaymentProcessor` (in `pay-core`) for tests and credential-free demos
- [x] Signed webhook endpoint: raw-body verification, replay guard (`409`),
      webhook → local-row sync, normalized `PayChargeEvent` / `PaySubscriptionEvent` /
      `PayInvoiceEvent` / `PayPaymentMethodEvent` / `PayRawWebhookEvent`
- [x] Toggleable billing emails (`pay.mail.*`): receipt, refund, payment-action-required,
      trial-will-end, renewal; SMTP or logging sender
- [x] Flyway migrations shipped in-jar (`db/migration/pay`, `pay_auth`, `pay_admin`)
- [x] Password auth: `PayUser`, `UserDetailsService`, bcrypt, email verification,
      password reset, account lockout
- [x] OAuth2 login (Google / GitHub / any OIDC provider Spring Security supports),
      auto-linked to a `PayUser`
- [x] Optional bridge: new-user registration auto-creates a `PayCustomer`
- [x] Server-rendered admin UI (`pay-admin`): customers, subscriptions, charges, MRR,
      audit log; path-scoped security, opt-in, auth-mechanism agnostic
- [x] Micrometer billing metrics + a Stripe health indicator
- [x] GitHub Actions CI + tag-triggered publish to GitHub Packages

## Deliberately out of scope for 0.1 (see roadmap)

- Additional processors (Paddle, Braintree, PayPal) — the registry is designed for
  them; only Stripe + Fake ship now
- Self-hosted OAuth2/OIDC **provider** (issuing tokens for your own API) —
  0.1 only covers OAuth2 **login** (consuming an external IdP). If you need to
  issue your own tokens, pair this with `spring-boot-starter-oauth2-resource-server`
  or Spring Authorization Server directly for now.
- PDF receipts / invoices, dunning &amp; retry logic, usage-based (metered) billing,
  multi-currency conversion, Stripe Connect

## Building

```bash
./gradlew build          # compile + test + coverage gate + assemble, every module
./gradlew test           # tests only (integration tests need Docker)
openspec validate --all --strict
```

Requires JDK 21 (a toolchain is auto-provisioned if none is on `PATH`). The
autoconfigure / auth / admin integration tests need Docker for Testcontainers
PostgreSQL; `pay-stripe` tests run offline against WireMock fixtures.
