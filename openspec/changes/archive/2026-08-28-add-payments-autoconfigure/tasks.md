## 1. Properties & validation
- [x] 1.1 Add `stripe.connectTimeout` / `stripe.readTimeout` (`Duration`, defaults `5s` / `10s`) and `metrics.enabled` (default true) to `PayProperties`
- [x] 1.2 Annotate `PayProperties` `@Validated`; `@NotBlank` on `stripe.apiKey` guarded by `stripe.enabled`
- [x] 1.3 A `@PostConstruct` (or `InitializingBean`) validator throws `IllegalStateException` with an actionable message when: `stripe.enabled` && blank `apiKey`; `autoWebhookEndpoint` && `stripe.enabled` && blank `webhookSecret`
- [x] 1.4 `spring-configuration-metadata` descriptions for every property (configuration processor already on)

## 2. Core wiring
- [x] 2.1 `PayAutoConfiguration`: `@EntityScan`/`@EnableJpaRepositories` cover the new entities/repos; declare `WebhookIdempotencyGuard` bean (`JpaWebhookIdempotencyGuard`)
- [x] 2.2 Keep `PayEventDispatcher` bean; inject the new repositories
- [x] 2.3 Declare `PaymentProcessorRegistry` bean from `ObjectProvider<PaymentProcessor>` + `pay.default-processor` (defaults to the sole processor when only one bean exists)
- [x] 2.4 `PayStripeAutoConfiguration`: build a `StripeClient` bean via `StripeClientFactory` from `pay.stripe.api-key` + `connect-timeout` / `read-timeout` (`@ConditionalOnMissingBean(StripeClient.class)` so an app can supply its own); construct `StripeProcessor` from that client + the `pay-core` repositories; keep `@ConditionalOnClass(com.stripe.StripeClient)` + `@ConditionalOnProperty(pay.stripe.enabled)`; use `@ConditionalOnMissingBean(name = "stripePaymentProcessor")` (multiple processors may coexist)
- [x] 2.5 Webhook controller resolves the processor via `registry.find(pathSegment)` → `404` when absent

## 3. Webhook endpoint
- [x] 3.1 `PayWebhookController` reads the raw body as `byte[]`/`String` with no pre-parse; path `${pay.webhook-path}/{processorName}`
- [x] 3.2 Unknown `processorName` → `404`
- [x] 3.3 `parseWebhook` throws `PayInvalidWebhookSignatureException` → `400` (logged at warn, no stack trace of the body)
- [x] 3.4 Idempotency: `guard.markReceived(...)`; if already processed → `409` (no dispatch)
- [x] 3.5 On success path, call `dispatcher.dispatch`; wrap listener invocation so a thrown `@EventListener` is logged at error but the response is still `200`; then `guard.markProcessed(...)`
- [x] 3.6 Any other exception before/within dispatch (not listener) → `500` + error log (provider will retry)
- [x] 3.7 Document the "broken listener must not cause infinite provider retries" tradeoff in Javadoc

## 4. Metrics
- [x] 4.1 `PayMetricsAutoConfiguration` `@ConditionalOnClass(MeterRegistry)` + `@ConditionalOnProperty(pay.metrics.enabled)`
- [x] 4.2 Counter `pay.webhooks.received` tags `type`, `processor`; `Timer` `pay.webhooks.processing.duration`
- [x] 4.3 Counter `pay.charges.total` tag `status`, incremented from a `PayChargeEvent` listener
- [x] 4.4 Gauge `pay.subscriptions.active` bound to `PaySubscriptionRepository.countByStatus(ACTIVE)`
- [x] 4.5 Metric instrumentation lives in the autoconfigure module, not in `pay-core`/`pay-stripe`

## 5. Health indicator
- [x] 5.1 `PayStripeHealthIndicator` `@ConditionalOnClass(HealthIndicator)` + `@ConditionalOnBean(PaymentProcessor)`
- [x] 5.2 `health()` calls a cheap Stripe read (`Balance.retrieve`) with a short timeout; `UP` on success, `DOWN` with sanitized detail on `AuthenticationException`/connection failure
- [x] 5.3 Never log or expose the API key in health detail

## 6. Migrations (`db/migration/pay/`)
- [x] 6.1 Extend `V1__create_pay_tables.sql`: `pay_customers` (+ `email`, `name`, `currency`, `metadata jsonb`), `pay_charges` (+ `failure_code`, `failure_message`, `payment_method_id`, card snapshot cols, status enum values), `pay_subscriptions` (+ `current_period_start`, `quantity`, `price_id`)
- [x] 6.2 New tables: `pay_payment_methods`, `pay_invoices`, `pay_prices`, `pay_webhook_event_log`
- [x] 6.3 `id` columns are `uuid` (UUIDv7 generated app-side); FKs: `ON DELETE CASCADE` for `pay_payment_methods.pay_customer_id`; `ON DELETE RESTRICT` for `pay_charges`/`pay_subscriptions`/`pay_invoices` → `pay_customers`
- [x] 6.4 Unique index on every `processor_id` column and on `pay_webhook_event_log (processor, processor_event_id)`; `pay_prices` unique on `(processor, processor_id)`
- [x] 6.4a `last_event_at timestamptz NULL` on `pay_customers`, `pay_charges`, `pay_subscriptions`, `pay_invoices`, `pay_payment_methods`, `pay_prices`, and `synced_at timestamptz NULL` on `pay_webhook_event_log` (stale-sync guard; `add-webhook-state-sync` owns the behaviour, the nullable columns ship here in V1)
- [x] 6.5 Header comment showing the required `spring.flyway.locations` entry
- [x] 6.6 Keep dialect PostgreSQL; note in README how to swap for another DB

## 7. Registration & starter
- [x] 7.1 `AutoConfiguration.imports` lists `PayAutoConfiguration`, `PayStripeAutoConfiguration`, `PayWebhookWebAutoConfiguration`, `PayMetricsAutoConfiguration`, `PayStripeHealthAutoConfiguration` (ordering via `@AutoConfiguration(after=...)`)
- [x] 7.2 `pay-starter` still just `api(project(":pay-autoconfigure"))` + `api(project(":pay-stripe"))` + `runtimeOnly` postgres/flyway
- [x] 7.3 `pay-autoconfigure/build.gradle.kts`: add `optional`/`compileOnly` actuator + micrometer, `testImplementation` testcontainers-postgres + `spring-boot-starter-test`

## 8. Tests (`@SpringBootTest` + Testcontainers Postgres)
- [x] 8.1 Context loads with minimal config (`api-key`, `webhook-secret` set)
- [x] 8.2 Missing `api-key` with `stripe.enabled=true` → context fails with the actionable message
- [x] 8.3 Webhook: bad signature → `400`; valid new event → `200` + entity event published; replay of same event id → `409`, no second publish
- [x] 8.4 Webhook: domain listener throws → still `200`, error logged, event marked processed
- [x] 8.5 Webhook: dispatcher throws before listener → `500`
- [x] 8.6 Flyway migration applies cleanly on an empty Postgres container; all unique indexes present
- [x] 8.7 Health indicator reports `DOWN` with an obviously-invalid key (WireMock Stripe stub returning 401)
- [x] 8.8 Metrics: `pay.webhooks.received` increments with correct tags after a delivery

## 9. Verify
- [x] 9.1 `./gradlew :pay-autoconfigure:build :pay-starter:build` green
- [x] 9.2 `openspec validate --strict` passes

## Notes

**All tests run everywhere — no Docker.** `PayPropertiesTest`,
`PayWebhookControllerTest` (status contract 400/404/409/500/200 + raw-body
integrity), `PayStripeHealthIndicatorTest` (WireMock, no key leak) and
`PayMetricsTest` (counter/timer/gauge) are plain unit tests.
`PaymentsIntegrationTest` (`@SpringBootTest`) — 8.1 context load, 8.3/8.4
end-to-end webhook + broken-listener-still-200, 8.6 migration +
`ddl-auto=validate`, 8.8 counter increment — runs against a real PostgreSQL
started in-process by `io.zonky.test:embedded-postgres` (binary cached under
`~/.embedded-pg`), so it executes on every machine, not just CI.

**Task 1.2 deviation:** `PayProperties` is **not** `@Validated`. Bean Validation
without a provider on the classpath throws `NoProviderFoundException` at context
refresh, and `pay-starter` does not pull `spring-boot-starter-validation`. The
guarded fail-fast check is the `@PostConstruct validate()` (tasks 1.3), which
needs no provider and covers both the blank-`api-key` and blank-`webhook-secret`
cases.

**Idempotency-guard fix (during test-hardening):** `JpaWebhookIdempotencyGuard.markReceived`
now checks for an existing row first (already-processed → skip, received-but-
unfinished → re-run) and only inserts when absent. The previous
`@Transactional(REQUIRES_NEW)` + caught `DataIntegrityViolationException` left the
new transaction rollback-only, so a replayed webhook produced an
`UnexpectedRollbackException` → `500` instead of `409`.
