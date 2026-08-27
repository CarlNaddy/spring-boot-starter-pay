## 1. Package & config
- [ ] 1.1 Ensure sources are under `dev.payspring.demo` (coordinate with `bootstrap-build-toolchain`)
- [ ] 1.2 `application.yml`: Postgres datasource, `spring.flyway.locations=classpath:db/migration/pay,classpath:db/migration/pay_auth`, Google client registration from env, `pay.stripe.*` from env, no `spring.mail.host`
- [ ] 1.3 `application-local.yml` documenting how to run against a local Postgres (or `spring-boot-docker-compose` with a `compose.yaml`)

## 2. Web + views
- [ ] 2.1 `HomeController` + `home.html` (shows auth state, links)
- [ ] 2.2 `register.html` posting to `/pay/auth/register`; `login.html` posting to `/pay/auth/login`
- [ ] 2.3 `verify-result.html` landing page for the post-verification redirect
- [ ] 2.4 `password-reset-request.html` + `password-reset-confirm.html`
- [ ] 2.5 `billing.html`: current subscription + "Subscribe to Pro", "Swap plan", "Cancel" forms
- [ ] 2.6 All forms carry the CSRF token; templates use the Thymeleaf security dialect

## 3. Billing service
- [ ] 3.1 `DemoBillingService` injects `PaymentProcessor` + `PayCustomerRepository` + `PaySubscriptionRepository`
- [ ] 3.2 `subscribeCurrentUserToPro(principal)` → `findOrCreateCustomer` → `subscribe(priceId, key)`
- [ ] 3.3 `swapPlan` / `cancel(atPeriodEnd)` wrappers
- [ ] 3.4 No `com.stripe.*` import anywhere in the sample

## 4. Event listeners
- [ ] 4.1 Keep `BillingEventListener` (charge + subscription)
- [ ] 4.2 Add handlers for `PayInvoiceEvent`, `PayPaymentMethodEvent`, and `PayRawWebhookEvent`, logging the normalized type
- [ ] 4.3 Javadoc: "this is the entire integration surface — no Stripe types"

## 4a. Admin + checkout + fake mode
- [ ] 4a.1 Add `implementation(project(":pay-admin-autoconfigure"))`; add `classpath:db/migration/pay_admin` to `spring.flyway.locations`
- [ ] 4a.2 Seed a `ROLE_PAY_ADMIN` user on startup (dev only) so `/pay/admin` is usable
- [ ] 4a.3 "Subscribe with Checkout" + "Manage billing" buttons wired to `createCheckoutSession` / `createBillingPortalSession`
- [ ] 4a.4 `application-demo-fake.yml` with `pay.default-processor=fake`; document `--spring.profiles.active=demo-fake` for a credential-free run

## 5. End-to-end test
- [ ] 5.1 `@SpringBootTest(webEnvironment=RANDOM_PORT)` with Testcontainers Postgres + WireMock stubbing Stripe
- [ ] 5.2 Capture verification token via a test `PayEmailSender` (or an appender on `LoggingPayEmailSender`)
- [ ] 5.3 Journey: register → verify → login (cookie jar) → subscribe → POST a signed `customer.subscription.created` fixture to `/pay/webhooks/stripe` → assert a `PaySubscriptionEvent` of type `SUBSCRIPTION_CREATED` was observed
- [ ] 5.4 Assert the webhook replay returns `409` on a second POST

## 6. README samples test
- [ ] 6.1 `ReadmeSamplesTest` extracts fenced `java` blocks tagged `sample` from each module README and compiles/runs them (or keeps the canonical snippet in test source and asserts the README matches)
- [ ] 6.2 Wire it into `:samples:demo-app:test`

## 7. Verify
- [ ] 7.1 `./gradlew :samples:demo-app:test` green (Docker required)
- [ ] 7.2 App boots locally against a real Postgres with only env vars set
- [ ] 7.3 `demo-app` is not published (no `maven-publish`)
- [ ] 7.4 `openspec validate --strict` passes
