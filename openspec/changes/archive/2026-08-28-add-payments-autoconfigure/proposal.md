## Why
`pay-autoconfigure` + `pay-starter` are what a consuming app actually depends on.
They must wire the `PaymentProcessor`, the event dispatcher, the idempotency
guard, a hardened webhook HTTP endpoint, Micrometer metrics, an Actuator health
indicator, and ship the payments Flyway migrations in-jar — all with fail-fast
config validation (SPEC §2.3, §4.3, §6). The scaffold has a minimal autoconfig
and a webhook controller that only handles the happy path and bad signature.

## What Changes
- **PayProperties** — complete the namespace: `stripe.connect-timeout`,
  `stripe.read-timeout`, `metrics.enabled`, keep `auto-webhook-endpoint`,
  `webhook-path`, `stripe.enabled/api-key/webhook-secret`. Add `@Validated` +
  `@PostConstruct` cross-field checks.
- **PayStripeAutoConfiguration** — pass timeouts into `StripeProcessor`; fail
  startup when `stripe.enabled` and `api-key` blank, or webhooks enabled and
  `webhook-secret` blank.
- **PayAutoConfiguration** — also declare the `WebhookIdempotencyGuard` bean, the
  `PaymentProcessorRegistry` bean (built from all `PaymentProcessor` beans +
  `pay.default-processor`), and the repositories/entity scan for the new entities.
- **PayWebhookController** — full status contract: `400` bad signature, `409`
  duplicate event id (idempotency), `500` + log on processing exception (provider
  retries), `200` on success **even if a domain `@EventListener` throws** (log,
  don't 500). Preserve the raw body.
- **PayMetricsAutoConfiguration** — Micrometer `pay.charges.total{status}`,
  `pay.subscriptions.active`, `pay.webhooks.received{type,processor}`,
  `pay.webhooks.processing.duration`.
- **PayHealthIndicator** — Actuator `HealthIndicator` pinging Stripe `/v1/balance`.
- **Migrations** — extend `db/migration/pay/V1__create_pay_tables.sql` to the
  full §2.1 schema; add `pay_payment_methods`, `pay_invoices`,
  `pay_webhook_event_log`; FK `ON DELETE CASCADE`/`RESTRICT` per §3.1; unique
  index on every processor-id column.
- **pay-starter** — unchanged shape; verify it aggregates the new beans.
- Register new autoconfigs in `AutoConfiguration.imports`.

## Impact
- Affected specs: `payments-autoconfigure` (new)
- Affected code: `pay-autoconfigure/src/main/java/dev/payspring/autoconfigure/**`,
  `pay-autoconfigure/src/main/resources/db/migration/pay/*.sql`,
  `.../AutoConfiguration.imports`, `pay-autoconfigure/build.gradle.kts` (actuator,
  micrometer, flyway, testcontainers), `pay-starter/build.gradle.kts`
- Depends on `add-payments-core`, `add-payment-processor-registry`, and
  `add-payments-stripe`.
- The webhook controller's `dispatch` step is extended by `add-webhook-state-sync`
  to run the sync writer before publishing events; this change ships the
  controller with the status contract and a no-op sync seam.
