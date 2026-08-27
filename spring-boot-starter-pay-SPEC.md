# spring-boot-starter-pay — Complete Implementation Spec

Status: pre-implementation contract. Nothing in the final delivered code should
require a follow-up "TODO", a stub method, or a mocked-out branch. Every item
below is either shipped working, or explicitly listed under **Out of Scope**.

---

## 0. Definition of Done (applies to every module)

A module is not done until all of the following hold:

1. **No stubs.** Every public method has a real implementation. If a feature
   genuinely can't be finished without a decision from you (e.g. "which email
   provider"), it's resolved in this spec now, not left as a `// TODO` later.
2. **Compiles and passes `./gradlew build`** including tests, with no
   `@Disabled` tests.
3. **Integration-tested against a real dependency**, not just mocks:
   - Stripe → Testcontainers is not applicable (no local Stripe), so we use
     Stripe's official test-mode API with a real (free) test API key, plus
     WireMock-recorded fixtures for CI so tests don't need live network/secrets.
   - Postgres → Testcontainers (real Postgres in a container, real Flyway
     migration run, real JPA queries).
   - OAuth2 login → Spring Security's `spring-security-test` + a stubbed
     Authorization Server (Testcontainers `wiremock` or `spring-authorization-server`
     in test scope) so the full redirect/token exchange flow is exercised,
     not just the post-token linking logic.
4. **Javadoc on every public class/interface** explaining purpose and
   extension points (this is a library — consumers read the Javadoc, not the
   source).
5. **Config validated at startup** — invalid property combinations
   (e.g. Stripe enabled with no API key) fail fast with a clear exception,
   not a silent NPE at first use.
6. **README section** for the module with a working code sample that is
   itself compiled and run in a test (so docs can't drift from behavior).

---

## 1. Scope

### 1.1 In scope, v1.0 (the "complete" release this spec covers)

| Area | Covered |
|---|---|
| Payments core | Customer, PaymentMethod, Charge (PaymentIntent-based), Refund, Subscription, Invoice, Price/Product sync |
| Processor | Stripe only, fully implemented (Paddle/Braintree explicitly out of scope, see §9) |
| Webhooks | Full Stripe event catalog relevant to billing (§4.4), signature verification, replay protection, retry-safe idempotent handling |
| Auth | Password auth, OAuth2 login (Google + GitHub + generic OIDC), email verification, password reset, account lockout, session-based auth (JWT explicitly out of scope for v1, see §9) |
| Multi-tenancy | Billing owner can be a `User` or a `Team`/`Organization` — polymorphic owner design, not hardcoded to User |
| Admin/ops | Structured logging, Micrometer metrics, health indicator |
| Testing | Unit + integration test suite, >80% line coverage on pay-core/pay-stripe/pay-auth |
| Docs | Full README per module + one runnable sample app exercising every feature |
| Packaging | Publishable to Maven Central (or GitHub Packages as interim) with proper POM metadata, sources+javadoc jars |

### 1.2 Explicitly out of scope for v1 (tracked, not silently dropped)

- Additional processors (Paddle, Braintree, PayPal) — architecture supports adding them, none shipped.
- JWT/stateless auth and a self-hosted OAuth2 **authorization server** (issuing tokens for your own API). v1 ships OAuth2 **client** (login via external IdP) only.
- Usage-based/metered billing, invoicing PDFs, dunning email sequences.
- Admin UI / dashboard.
- Multi-currency conversion (multi-currency *storage* is supported; conversion is not).
- SCA/3-D Secure custom UI (delegated to Stripe's hosted `PaymentElement`/Checkout — see §4.2).

---

## 2. Module Inventory (exact class list)

### 2.1 `pay-core` (no Spring Boot dependency, JPA + API only)

**Domain entities** (`dev.payspring.core.model`)
- `PayCustomer` — done in scaffold, extend with `email`, `name`, `currency`, `metadata` (JSON column via `@JdbcTypeCode`).
- `PayPaymentMethod` — **new**: `id`, `payCustomer`, `processor`, `processorId`, `type` (card/bank/etc), `brand`, `last4`, `expMonth`, `expYear`, `isDefault`.
- `PayCharge` — extend scaffold with `status` enum (`REQUIRES_ACTION`, `SUCCEEDED`, `FAILED`, `REFUNDED`, `PARTIALLY_REFUNDED`), `amount`, `currency`, `failureCode`, `failureMessage`, `paymentMethod` FK.
- `PaySubscription` — extend with `status` enum (`TRIALING`, `ACTIVE`, `PAST_DUE`, `CANCELED`, `UNPAID`, `INCOMPLETE`), `currentPeriodStart/End`, `cancelAtPeriodEnd`, `trialEndsAt`, `priceId`, `quantity`.
- `PayInvoice` — **new**: `id`, `subscription` (nullable, for one-off invoices), `customer`, `processorId`, `status`, `amountDue`, `amountPaid`, `hostedInvoiceUrl`, `periodStart/End`.
- `PayWebhookEventLog` — **new**: `id`, `processor`, `processorEventId` (unique index — this is the idempotency key), `type`, `receivedAt`, `processedAt`, `payload` (raw JSON, for replay/debugging).
- `Money` (value type, done) — extend with arithmetic + currency-mismatch guard exceptions.

**Interfaces** (`dev.payspring.core.processor`)
- `PaymentProcessor` — extend the scaffold's interface: add `syncPrice(String priceId)`, `listInvoices(PayCustomer)`, `createSetupIntent(PayCustomer)` (for saving a card without charging), `retrievePaymentMethod`.

**Repositories** — one Spring Data JPA repo per entity, all in `pay-core` (interfaces only — `pay-core` can depend on `spring-data-jpa` as an API dependency without depending on Boot autoconfiguration).

**Idempotency service** (`dev.payspring.core.webhook`)
- `WebhookIdempotencyGuard` — `boolean alreadyProcessed(String processor, String eventId)` / `void markProcessed(...)`, backed by `PayWebhookEventLog`. This is what makes webhook replay (Stripe retries on non-2xx, or manual redelivery) safe.

**Events** — scaffold's `PayChargeEvent`/`PaySubscriptionEvent`, add `PayInvoiceEvent`, `PayPaymentMethodEvent`.

**Exceptions** — `PayProcessorException` (base, carries processor + raw error code), `PayCardDeclinedException`, `PayInvalidWebhookSignatureException`, `PayCustomerNotFoundException`.

### 2.2 `pay-stripe`

- `StripeProcessor implements PaymentProcessor` — every method a real `stripe-java` SDK call, not a placeholder. Full method table in §4.
- `StripeWebhookVerifier` — wraps `com.stripe.net.Webhook.constructEvent`, throws `PayInvalidWebhookSignatureException` on failure.
- `StripeEventMapper` — translates ~15 Stripe event types (§4.4) into `PayWebhookEvent` + triggers the right domain event via `PayEventDispatcher`.
- `StripeErrorTranslator` — maps `StripeException` subtypes (`CardException`, `InvalidRequestException`, `RateLimitException`, `ApiConnectionException`) to `pay-core` exceptions so consuming code never imports `com.stripe.*`.
- `StripeIdMapper` — small helper centralizing "how do we encode `ownerType:ownerId` into Stripe customer metadata" so it's consistent everywhere.

### 2.3 `pay-autoconfigure`

- `PayAutoConfiguration` (done in scaffold, extend `@Import` list)
- `PayStripeAutoConfiguration` (done, add `RestClient`/`HttpClient` timeout config via properties)
- `PayWebhookWebAutoConfiguration` + `PayWebhookController` — extend scaffold: return `409` on duplicate event id (idempotency), `400` on bad signature, `500` + log on processing exception (Stripe will retry), always `200` on successful processing even if the *domain* listener throws (log it, don't 500 — a broken listener shouldn't cause Stripe to hammer retries forever; document this tradeoff).
- `PayMetricsAutoConfiguration` — **new**: registers Micrometer counters/timers: `pay.charges.total{status}`, `pay.subscriptions.active`, `pay.webhooks.received{type,processor}`, `pay.webhooks.processing.duration`.
- `PayHealthIndicator` — **new**: Spring Boot Actuator `HealthIndicator` that pings Stripe's `/v1/balance` (cheap, no side effects) to confirm API key validity.

### 2.4 `pay-starter` — dependency aggregator, unchanged shape.

### 2.5 `pay-auth`

**Entities** (`dev.payspring.auth.model`)
- `PayUser` (scaffold, extend: `name`, `lockedUntil`, `failedLoginAttempts`, `passwordResetToken`, `passwordResetExpiresAt`, `emailVerificationToken`, `emailVerificationExpiresAt`).
- `PayOAuthIdentity` (scaffold, keep).
- `PayTeam` — **new**, for multi-tenant billing: `id`, `name`, `ownerUser` (creator), optional — only needed if the app wants team billing; ships but not force-used.
- `PayTeamMembership` — **new**: `team`, `user`, `role` (`OWNER`/`ADMIN`/`MEMBER`).

**Services**
- `PayRegistrationService` (scaffold, extend: publish verification email via `PayEmailSender`).
- `PayEmailVerificationService` — **new**: `generateToken`, `verify(token)`, `resend(email)` with rate limiting (max 1 resend per 60s per account — in-memory `Bucket4j` or simple DB timestamp check, ship the simple version).
- `PayPasswordResetService` — **new**: `requestReset(email)`, `resetPassword(token, newPassword)`, tokens expire in 30 min, single-use.
- `PayLoginAttemptService` — **new**: tracks failed logins, locks account for 15 min after 5 failures, backing `AuthenticationFailureBadCredentialsEvent`/`AuthenticationSuccessEvent` listeners.
- `PayOAuth2UserService` (scaffold, extend: publish event — already fixed).
- `PayUserDetailsService` (scaffold, extend: check `lockedUntil`, `emailVerified` before allowing login, via `UserDetails.isAccountNonLocked()`/`isEnabled()`).

**Email abstraction** (`dev.payspring.auth.email`)
- `PayEmailSender` interface — `void send(PayEmail email)`.
- `SmtpPayEmailSender` — real `JavaMailSender`-backed default implementation (Spring Boot autoconfigures `JavaMailSender` from `spring.mail.*` properties — this is a real, complete implementation, not a mock, it just requires the consumer to supply SMTP credentials same as any Spring Boot app).
- `LoggingPayEmailSender` — **real** fallback impl (not a mock) used when no `spring.mail.host` is set — logs the email content + verification link at INFO level, so local dev works with zero config. This is intentionally a legitimate no-op-transport implementation, documented as dev-only.
- Email templates: plain-text + Thymeleaf HTML templates for verification, password-reset, shipped as classpath resources under `templates/pay-auth/`.

**Web** (`dev.payspring.auth.web`)
- `PayRegistrationController` (scaffold, extend).
- `PayEmailVerificationController` — `GET /pay/auth/verify?token=...`.
- `PayPasswordResetController` — `POST /pay/auth/password-reset/request`, `POST /pay/auth/password-reset/confirm`.
- `PayAccountController` — `GET /pay/auth/me`, `POST /pay/auth/change-password`.
- Request/response DTOs as Java records, all with Bean Validation annotations (`@Email`, `@Size(min=12)` for passwords, etc).

### 2.6 `pay-auth-autoconfigure`

- `PayAuthAutoConfiguration` (scaffold, extend with the new beans above).
- `PayAuthSecurityAutoConfiguration` — full `SecurityFilterChain`: CSRF enabled for browser flows (disabled only for `/pay/webhooks/**` which use signature verification instead), session fixation protection, `BadCredentialsException` → generic "invalid email or password" (no user enumeration), remember-me cookie support (`spring.security.remember-me` wiring), logout endpoint.
- `PayCustomerBridgeAutoConfiguration` (scaffold, already fixed).
- `PayAuthMailAutoConfiguration` — **new**: wires `SmtpPayEmailSender` if `spring.mail.host` is set, else `LoggingPayEmailSender`.

---

## 3. Database Schema (complete DDL, both migration sets)

### 3.1 `pay-autoconfigure` — `db/migration/pay/V1__create_pay_tables.sql` (extend scaffold)

Full column list per entity in §2.1 above, plus:
- `pay_payment_methods`, `pay_invoices`, `pay_webhook_event_log` tables (new).
- All FKs `ON DELETE CASCADE` where the child is meaningless without the parent (e.g. payment methods without a customer), `ON DELETE RESTRICT` where history must be preserved (e.g. charges reference customer, don't cascade-delete billing history).
- Every processor-id column gets a unique index (prevents duplicate-webhook-driven double inserts even before the idempotency guard kicks in — belt and suspenders).

### 3.2 `pay-auth-autoconfigure` — `db/migration/pay_auth/V1__create_pay_auth_tables.sql` (extend scaffold)

- Add columns for lockout/reset/verification tokens (§2.5).
- Add `pay_teams`, `pay_team_memberships` tables.
- `V2__pay_auth_indexes.sql` — index on `password_reset_token`, `email_verification_token` (both unique, nullable).

---

## 4. Stripe Integration — exact method table

| `PaymentProcessor` method | Stripe SDK call(s) |
|---|---|
| `createCustomer` | `Customer.create()` with `email`, `name`, `metadata={ownerType,ownerId}` |
| `findOrCreateCustomer` | Query `pay_customers` first; only calls Stripe if not found |
| `createSetupIntent` | `SetupIntent.create()` — used by frontend to save a card via Stripe Elements without charging |
| `charge` | `PaymentIntent.create()` with `customer`, `amount`, `currency`, `payment_method`, `confirm=true`, `off_session` flag configurable |
| `refund` | `Refund.create()` |
| `subscribe` | `Subscription.create()` with `items=[{price}]`, `payment_behavior=default_incomplete`, trial handling via `trial_period_days` param |
| `cancelSubscription` | `Subscription.update(cancel_at_period_end)` or `Subscription.cancel()` depending on `atPeriodEnd` |
| `swapPlan` | `Subscription.update()` with `items` replace + `proration_behavior=create_prorations` |
| `syncPrice` | `Price.retrieve()` — used to keep local `priceId` metadata (amount/interval) in sync for display without re-calling Stripe on every page load |
| `listInvoices` | `Invoice.list()` |
| `parseWebhook` | `Webhook.constructEvent()` |

### 4.1 Idempotency on writes

Every mutating Stripe call (`create`, `charge`, `refund`, `subscribe`) passes an
`Idempotency-Key` header derived from a deterministic key (e.g.
`"charge:" + ownerId + ":" + clientRequestId`), so retried application code
(e.g. a user double-clicking "Pay") cannot double-charge. `RequestOptions`
builder wraps this consistently in `StripeProcessor`.

### 4.2 SCA / 3-D Secure

`charge()` returns a `PayCharge` with status `REQUIRES_ACTION` when Stripe
returns a PaymentIntent needing additional authentication, plus the
`client_secret`, so the frontend can call `stripe.confirmCardPayment()` —
this is Stripe's required pattern for EU/UK regulatory compliance
(SCA/PSD2) and is **not optional** to implement correctly if you'll have
European customers.

### 4.3 Webhook signature verification

`StripeWebhookVerifier` requires `pay.stripe.webhook-secret`; the auto-config
fails startup if webhooks are enabled but no secret is set (fail fast, not a
silent security hole).

### 4.4 Full webhook event catalog handled (not partial)

```
customer.created, customer.updated, customer.deleted
payment_method.attached, payment_method.detached
payment_intent.succeeded, payment_intent.payment_failed, payment_intent.requires_action
charge.refunded, charge.dispute.created
customer.subscription.created, customer.subscription.updated,
customer.subscription.deleted, customer.subscription.trial_will_end
invoice.paid, invoice.payment_failed, invoice.finalized
```

Each maps to exactly one `dev.payspring.core.event.*` publish, documented in
a table in the module README so consumers know exactly what to `@EventListener` for.

---

## 5. Auth flows — exact sequences

### 5.1 Password registration → verification
1. `POST /pay/auth/register {email,password}` → validates password strength (min 12 chars, checked against a small common-password blocklist shipped as a resource file — not calling an external breach API, that's a network dependency v1 won't require) → creates `PayUser` (`emailVerified=false`) → publishes `PayUserRegisteredEvent` → `PayEmailVerificationService` generates token, sends email.
2. User clicks link → `GET /pay/auth/verify?token=...` → sets `emailVerified=true`, invalidates token, redirects to configurable `pay.auth.post-verification-redirect` URL.
3. Login blocked (`403` with clear error) until verified, if `pay.auth.require-email-verification=true` (default). Configurable off for apps that want post-signup access.

### 5.2 OAuth2 login
Standard Spring Security `oauth2Login()` flow; `PayOAuth2UserService` intercepts post-token-exchange, as scaffolded. Email is trusted as pre-verified for Google/GitHub (documented assumption).

### 5.3 Password reset
`POST /pay/auth/password-reset/request {email}` → always returns `202` regardless of whether the email exists (no user enumeration) → if it exists, emails a single-use, 30-minute token → `POST /pay/auth/password-reset/confirm {token, newPassword}`.

### 5.4 Account lockout
5 failed attempts within 15 minutes → account locked 15 minutes → `PayUserDetailsService.isAccountNonLocked()` returns false → generic "account temporarily locked" message.

---

## 6. Configuration Reference (complete — every property that will exist)

```yaml
pay:
  auto-webhook-endpoint: true
  webhook-path: /pay/webhooks
  stripe:
    enabled: true
    api-key: 
    webhook-secret: 
    connect-timeout: 5s
    read-timeout: 10s
  auth:
    auto-security-config: true
    require-email-verification: true
    post-verification-redirect: /
    password-reset-token-ttl: 30m
    email-verification-token-ttl: 24h
    lockout:
      max-attempts: 5
      lockout-duration: 15m
    public-paths: [/pay/auth/register, /login/**, /oauth2/**]
  metrics:
    enabled: true
```

Every property gets a `@ConfigurationProperties` class with validation
(`@NotBlank` on `api-key` when `enabled=true`, enforced via a
`@PostConstruct` check that throws `IllegalStateException` with an actionable
message, not a generic Spring startup failure trace).

---

## 7. Testing Plan (concrete, per module)

| Module | Test types | Key scenarios |
|---|---|---|
| pay-core | Unit | `Money` arithmetic + currency mismatch, entity equality/id generation |
| pay-stripe | Integration (Stripe test-mode key in CI secret + WireMock fixture replay for PR builds without secrets) | full customer→charge→refund lifecycle, subscription→swap→cancel lifecycle, webhook signature verify (valid/invalid/tampered), idempotency key reuse doesn't double-charge |
| pay-autoconfigure | `@SpringBootTest` w/ Testcontainers Postgres | context loads with minimal config, webhook endpoint returns 400 on bad sig / 200 + dedup on replay / 500 on processing error, actuator health check reflects Stripe API key validity |
| pay-auth | `@SpringBootTest` + Testcontainers Postgres + `spring-security-test` | full register→verify→login flow, password reset flow, lockout after 5 failures, OAuth2 login creates+links user (using a stub authorization server), CSRF enforced on state-changing endpoints, no user enumeration on password reset |
| samples/demo-app | End-to-end (`@SpringBootTest(webEnvironment=RANDOM_PORT)` + `TestRestTemplate`/`WebTestClient`) | the full user journey: register → verify → login → subscribe → simulated webhook → `BillingEventListener` fires |

CI: GitHub Actions, matrix on JDK 21, jobs: `build`, `test` (with Testcontainers, so `docker` service required), `publish` (tag-triggered).

---

## 8. Security Checklist (all must be true at ship)

- [ ] Passwords: bcrypt, cost factor 12, min length 12, common-password check
- [ ] CSRF enabled on all session-based state-changing endpoints
- [ ] No user enumeration on register/login/reset error messages
- [ ] Webhook endpoint: signature-verified, raw-body-preserved (no JSON re-serialization before verification, which would break signatures), idempotent
- [ ] All processor secrets (`api-key`, `webhook-secret`) validated non-blank at startup when enabled
- [ ] SQL injection: N/A by construction (JPA/Hibernate parameterized queries only, no native string-concat queries anywhere)
- [ ] Dependency scanning: OWASP Dependency-Check Gradle plugin wired into CI
- [ ] No secrets logged (Stripe API keys/webhook payloads redacted in log patterns — `PayWebhookEventLog.payload` stored but access-restricted; document this is sensitive data at rest)

---

## 9. Explicit Deferrals (so nothing is silently missing)

Anything not in §1.1 is deferred, tracked here rather than omitted silently:
Paddle/Braintree adapters, self-hosted OAuth2 authorization server / JWT
resource-server mode, metered billing, dunning emails, invoice PDFs, admin
UI, multi-currency conversion, custom SCA UI.

---

## 10. Delivery Plan (build order)

Each phase ends in a working, tested, mergeable state — not a partial module.

1. **pay-core** — entities, repos, interfaces, idempotency guard, exceptions. (~18 files)
2. **pay-stripe** — full `StripeProcessor` + mapper/verifier/error-translator + integration tests. (~10 files + fixtures)
3. **pay-autoconfigure + pay-starter** — autoconfig, webhook controller w/ idempotency, metrics, health indicator, migrations, integration tests. (~12 files)
4. **pay-auth** — entities, all services (registration/verification/reset/lockout/oauth2), email abstraction + templates, controllers + DTOs. (~28 files)
5. **pay-auth-autoconfigure** — security filter chain, mail autoconfig, bridge (already drafted), migrations, integration tests. (~10 files)
6. **samples/demo-app** — real Thymeleaf pages (register/login/verify/reset/subscribe), end-to-end test. (~15 files)
7. **CI + publishing** — GitHub Actions workflows, Maven Central POM metadata, CONTRIBUTING.md.

I'd build and hand off phase by phase (each is independently reviewable and
runnable) rather than one giant drop — that also means you can start
integrating pay-core/pay-stripe before auth is finished, if you want to
unblock work in parallel.

---

## Open decisions needed from you before coding starts

1. **Team/multi-tenant billing** — ship `PayTeam`/`PayTeamMembership` in v1 (§2.5), or billing owner = individual `User` only for now? Affects schema and `CustomerParams.ownerType` usage throughout.
2. **Session vs remember-me defaults** — plain session cookies fine, or do you need "remember me" out of the box for v1?
3. **Maven Central vs GitHub Packages** for publishing — Central requires a Sonatype namespace + GPG signing setup; GitHub Packages is faster to stand up. Which for v1?
4. **Minimum supported Spring Boot version** — pinning to 3.3.x (current) or do you need 3.2.x compatibility too?
