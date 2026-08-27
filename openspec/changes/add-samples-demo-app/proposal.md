## Why
The SPEC requires "one runnable sample app exercising every feature" (§1.1, §7)
and README code samples that are compiled and run in a test so docs cannot drift
(§0.6). The scaffold `demo-app` only has a `main` class and an event listener.

## What Changes
- Real Thymeleaf pages: register, login, verify-result, password-reset request +
  confirm, subscribe/manage-plan.
- A `DemoBillingService` showing `findOrCreateCustomer` → `subscribe` →
  `swapPlan` → `cancel` **and** the hosted `createCheckoutSession` /
  `createBillingPortalSession` flows, using only `pay-core` types.
- Keep `BillingEventListener`; add invoice + payment-method + raw-event listeners
  so every domain event type is demonstrated.
- Depend on `pay-admin-autoconfigure`; seed a `ROLE_PAY_ADMIN` user so
  `/pay/admin` is reachable in the running sample.
- A `demo-fake` profile that sets `pay.default-processor=fake` so the whole
  journey runs with no Stripe credentials.
- `application.yml` for local dev: Testcontainers-less Postgres via
  `spring-boot-docker-compose` **or** documented external Postgres; `LoggingPay
  EmailSender` (no `spring.mail.host`); Stripe test keys from env.
- End-to-end test `@SpringBootTest(webEnvironment=RANDOM_PORT)` + Testcontainers
  Postgres + WireMock Stripe: register → verify (token from log capture) → login
  → subscribe → simulated `customer.subscription.created` webhook → assert
  `BillingEventListener` fired.
- A `ReadmeSamplesTest` that compiles/executes the snippets embedded in each
  module README.
- Move package to `dev.payspring.demo` (also tracked in
  `bootstrap-build-toolchain`; whichever lands first does it).

## Impact
- Affected specs: `samples`
- Affected code: `samples/demo-app/src/main/**` (controllers, templates, service),
  `samples/demo-app/src/test/**`, `samples/demo-app/build.gradle.kts` (adds
  `pay-admin-autoconfigure`)
- Depends on all prior implementation changes, including `add-admin-ui`,
  `add-stripe-checkout-and-portal`, and `add-fake-processor`.
