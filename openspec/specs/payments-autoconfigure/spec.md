# payments-autoconfigure Specification

## Purpose
Spring Boot auto-configuration for the payments stack: `PayProperties`, the signed `POST ${pay.webhook-path}/{processor}` endpoint, the webhook→local-state sync and event-dispatch wiring, billing-email listeners, Micrometer metrics, and health — all activated by placing `pay-starter` on the classpath.

## Requirements

### Requirement: Zero-config wiring from the starter
Adding `pay-starter` plus `pay.stripe.api-key` and `pay.stripe.webhook-secret`
SHALL be sufficient to obtain a working `PaymentProcessor`, `PayEventDispatcher`,
`WebhookIdempotencyGuard`, and the `/pay/webhooks/{processor}` endpoint, with no
`@Configuration` in the host app.

#### Scenario: Minimal application
- **WHEN** a Spring Boot app depends on `pay-starter` and sets only the two Stripe properties
- **THEN** the context starts
- **AND** a single `PaymentProcessor` bean of type `StripeProcessor` is present
- **AND** `POST /pay/webhooks/stripe` is mapped

### Requirement: Fail-fast configuration validation
The autoconfiguration SHALL abort startup with an actionable message when
`pay.stripe.enabled` is true and `api-key` is blank, or when the webhook endpoint
is enabled and `webhook-secret` is blank. It SHALL NOT fail later with an NPE.

#### Scenario: Missing API key
- **WHEN** `pay.stripe.enabled=true` and no `api-key` is set
- **THEN** context refresh fails with a message naming `pay.stripe.api-key` and how to disable Stripe

#### Scenario: Missing webhook secret
- **WHEN** the webhook endpoint is enabled and `pay.stripe.webhook-secret` is blank
- **THEN** context refresh fails with a message naming `pay.stripe.webhook-secret`

### Requirement: Application-provided beans win
A host-defined `PayEventDispatcher`, `WebhookIdempotencyGuard`, or
`PaymentProcessorRegistry` bean SHALL override the autoconfigured one via
`@ConditionalOnMissingBean`. A host-defined processor bean SHALL be additive — it
joins the registry alongside the built-in ones rather than suppressing them.

#### Scenario: Custom processor joins the registry
- **WHEN** the host app declares its own `PaymentProcessor` bean named `paddlePaymentProcessor`
- **THEN** both it and the autoconfigured `stripePaymentProcessor` are in the `PaymentProcessorRegistry`
- **AND** `pay.default-processor` selects which one unqualified operations use

### Requirement: Webhook routing by processor name
The webhook controller SHALL resolve the target processor from the URL path
segment via `PaymentProcessorRegistry` and return `404` when no registered
processor matches.

#### Scenario: Unknown processor path
- **WHEN** `POST /pay/webhooks/paddle` arrives and no processor named `paddle` is registered
- **THEN** the response is `404`

#### Scenario: Two processors, correct routing
- **WHEN** both `stripe` and `fake` processors are registered and `POST /pay/webhooks/fake` arrives
- **THEN** the `fake` processor's `parseWebhook` handles it

### Requirement: Webhook endpoint status contract
The webhook controller SHALL return `404` for an unknown processor name, `400`
for a failed signature verification, `409` for an already-processed event id,
`500` when processing fails before or during dispatch, and `200` on success —
including when a domain `@EventListener` throws.

#### Scenario: Bad signature
- **WHEN** a request arrives whose signature does not verify
- **THEN** the response is `400` and no event is dispatched

#### Scenario: Duplicate delivery
- **WHEN** a provider redelivers an event whose id is already in `pay_webhook_event_log` as processed
- **THEN** the response is `409` and the dispatcher is not invoked a second time

#### Scenario: Broken domain listener
- **WHEN** signature and idempotency pass but a host `@EventListener` throws
- **THEN** the response is still `200`
- **AND** the error is logged
- **AND** the event id is marked processed so the provider stops retrying

#### Scenario: Processing failure before dispatch
- **WHEN** the idempotency guard or entity lookup fails with an unexpected exception
- **THEN** the response is `500` so the provider retries

### Requirement: Raw body preserved for verification
The webhook controller SHALL pass the exact received bytes to
`PaymentProcessor.parseWebhook`. It SHALL NOT deserialize and re-serialize the
body before signature verification.

#### Scenario: Body integrity
- **WHEN** a webhook request is received
- **THEN** the byte sequence handed to `parseWebhook` is identical to the request body

### Requirement: Payments schema shipped in-jar
The `pay-autoconfigure` jar SHALL contain Flyway migrations under
`db/migration/pay` creating `pay_customers`, `pay_charges`, `pay_subscriptions`,
`pay_payment_methods`, `pay_invoices`, `pay_prices`, and `pay_webhook_event_log`
with the full SPEC §2.1 column set (plus a nullable `last_event_at` on the
entity tables and `synced_at` on the event log), correct `ON DELETE` behaviour
per §3.1, and a unique index on every processor-id column.

#### Scenario: Migration on empty database
- **WHEN** Flyway runs `db/migration/pay` against an empty PostgreSQL database
- **THEN** all seven tables are created
- **AND** `pay_webhook_event_log` has a unique index on `(processor, processor_event_id)`
- **AND** `pay_prices` has a unique index on `(processor, processor_id)`
- **AND** `pay_payment_methods` cascades on customer delete while `pay_charges` restricts it

### Requirement: Billing metrics
When Micrometer is on the classpath and `pay.metrics.enabled` is not false, the
autoconfiguration SHALL register `pay.webhooks.received{type,processor}`,
`pay.webhooks.processing.duration`, `pay.charges.total{status}`, and
`pay.subscriptions.active`.

#### Scenario: Webhook increments its counter
- **WHEN** a `payment_intent.succeeded` webhook is processed
- **THEN** `pay.webhooks.received` with tags `type=CHARGE_SUCCEEDED,processor=stripe` increases by one
- **AND** `pay.webhooks.processing.duration` records a sample

### Requirement: Stripe health indicator
When Actuator is present, the autoconfiguration SHALL register a `HealthIndicator`
that performs a cheap, side-effect-free Stripe read and reports `DOWN` when the
API key is invalid or Stripe is unreachable, without exposing the key.

#### Scenario: Invalid API key
- **WHEN** the health endpoint is queried and Stripe returns 401
- **THEN** the indicator reports `DOWN`
- **AND** no part of the API key appears in the health details

### Requirement: Webhooks mirror processor state into local tables
On a verified, non-duplicate webhook, the system SHALL invoke a
`PayStateSynchronizer` that idempotently upserts the local `PaySubscription`,
`PayCharge`, `PayInvoice`, `PayPaymentMethod`, or `PayCustomer` the event
describes, **before** publishing the corresponding Spring event.

#### Scenario: Plan change made outside the app
- **WHEN** a `customer.subscription.updated` webhook arrives with a new price and period after an admin changed the plan in the Stripe dashboard
- **THEN** the local `PaySubscription` row's `priceId`, `currentPeriodStart/End`, and `quantity` are updated
- **AND** the `PaySubscriptionEvent` fires with the row already updated

#### Scenario: Refund initiated on the processor
- **WHEN** a `charge.refunded` webhook arrives for a charge the app never called `refund()` on
- **THEN** the local `PayCharge` `amountRefunded` and `status` are updated

#### Scenario: Renewal advances the period
- **WHEN** `invoice.paid` and `customer.subscription.updated` arrive at renewal
- **THEN** `currentPeriodStart/End` advance and status stays `ACTIVE`

### Requirement: Sync is idempotent and order-safe
Re-delivering or replaying a webhook SHALL NOT corrupt local state. A webhook
older than the row's last sync SHALL be skipped without a write.

#### Scenario: Out-of-order delivery
- **WHEN** an older `customer.subscription.updated` arrives after a newer one already synced
- **THEN** the synchronizer reports `SKIPPED_STALE` and the row is unchanged

#### Scenario: Duplicate delivery
- **WHEN** the same event id is delivered twice
- **THEN** the second delivery returns `409` and the synchronizer does not run again

### Requirement: Sync failure vs listener failure
A `PayStateSynchronizer` failure SHALL return `500` (so the provider retries) and
SHALL NOT mark the event processed. A domain `@EventListener` failure after a
successful sync SHALL still return `200`.

#### Scenario: Stripe retrieve fails during sync
- **WHEN** the synchronizer cannot fetch the authoritative object
- **THEN** the response is `500` and the event stays unprocessed for retry

#### Scenario: Listener throws after sync
- **WHEN** sync succeeds but a host `@EventListener` throws
- **THEN** the response is `200`, the error is logged, and the event is marked processed

### Requirement: Sync outcome metrics
The system SHALL emit `pay.webhooks.synced{type,processor,outcome}` for every
webhook, where `outcome` is one of `CREATED`, `UPDATED`, `SKIPPED_STALE`,
`SKIPPED_UNMAPPED`, `NOT_FOUND`.

#### Scenario: Counter reflects a created subscription
- **WHEN** a `customer.subscription.created` webhook creates a local row
- **THEN** `pay.webhooks.synced` with `outcome=CREATED` increments
