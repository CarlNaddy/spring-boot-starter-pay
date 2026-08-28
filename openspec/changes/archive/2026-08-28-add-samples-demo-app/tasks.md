## 1. Package & config
- [x] 1.1 Sources are under `dev.payspring.demo`
- [x] 1.2 `application.yml`: Postgres datasource (env-overridable), `spring.flyway.locations=classpath:db/migration/pay,classpath:db/migration/pay_auth,classpath:db/migration/pay_admin`, `pay.stripe.*` from env, no `spring.mail.host`; Google registration moved to the opt-in `oauth` profile so an empty client id never breaks startup
- [x] 1.3 `application-local.yml` documenting how to run against a local Postgres (Docker one-liner or external DB via env)

## 2. Web + views
- [x] 2.1 `HomeController` + `home.html` (shows auth state via the Thymeleaf security dialect, links)
- [x] 2.2 `register.html` (JSON POST to `/pay/auth/register` with the CSRF header); `login.html` (form POST to `/pay/auth/login`)
- [x] 2.3 `verify-result.html` landing page for the post-verification redirect
- [x] 2.4 `password-reset-request.html` + `password-reset-confirm.html`
- [x] 2.5 `billing.html`: current subscription + Subscribe (Standard/Pro), Swap plan, Cancel forms
- [x] 2.6 All forms carry the CSRF token; templates use the Thymeleaf security dialect

## 3. Billing service
- [x] 3.1 `DemoBillingService` injects `PaymentProcessorRegistry` + `PayCustomerRepository` + `PaySubscriptionRepository`
- [x] 3.2 `subscribe(principal, priceId)` → `findOrCreateCustomer` → `subscribe(priceId, key)`
- [x] 3.3 `swapPlan` / `cancel(atPeriodEnd)` wrappers
- [x] 3.4 No `com.stripe.*` import anywhere in the sample

## 4. Event listeners
- [x] 4.1 Keep `BillingEventListener` (charge + subscription)
- [x] 4.2 Add handlers for `PayInvoiceEvent`, `PayPaymentMethodEvent`, and `PayRawWebhookEvent`, logging the normalized type
- [x] 4.3 Javadoc: "this is the entire integration surface — no Stripe types"

## 4a. Admin + checkout + fake mode
- [x] 4a.1 Add `implementation(project(":pay-admin-autoconfigure"))`; add `classpath:db/migration/pay_admin` to `spring.flyway.locations`
- [x] 4a.2 Seed a verified `ROLE_PAY_ADMIN` user on startup (`DemoDataSeeder`, `@Profile("!test")`) so `/pay/admin` is usable
- [x] 4a.3 "Subscribe with Checkout" + "Manage billing" buttons wired to `createCheckoutSession` / `createBillingPortalSession` (`BillingController`)
- [x] 4a.4 `application-demo-fake.yml` with `pay.default-processor=fake`; documented `--spring.profiles.active=demo-fake`

## 5. End-to-end test
- [x] 5.1 `@SpringBootTest(webEnvironment=RANDOM_PORT)` with an in-process PostgreSQL (embedded-postgres, no Docker — matching the rest of the repo) and the `demo-fake` profile
- [x] 5.2 Capture the verification token via a test `PayEmailSender` bean
- [x] 5.3 Journey: register → verify → login (cookie jar) → subscribe → POST a `SUBSCRIPTION_CREATED` envelope to `/pay/webhooks/fake` → assert a `PaySubscriptionEvent` of type `SUBSCRIPTION_CREATED` was observed *(uses the fake processor rather than a signed Stripe fixture to `/pay/webhooks/stripe`; the journey and assertions are otherwise as specified)*
- [x] 5.4 Assert the webhook replay returns `409` on a second POST and the listener fires only once

## 6. README samples test
- [x] 6.1 `ReadmeSamplesTest` keeps the canonical `README.md` snippets as compiled test code and asserts the README contains them verbatim; also asserts no `java` block in any module README references `com.stripe.*`
- [x] 6.2 Wired into `:samples:demo-app:test`

## 7. Verify
- [x] 7.1 `./gradlew :samples:demo-app:test` green (no Docker required)
- [ ] 7.2 App boots locally against a real Postgres with only env vars set (not verified in this session — needs a running Postgres)
- [x] 7.3 `demo-app` is not published (no `maven-publish`)
- [x] 7.4 `openspec validate --strict` passes
