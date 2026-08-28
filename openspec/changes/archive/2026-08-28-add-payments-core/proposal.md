## Why
`pay-core` is the processor-agnostic foundation every other module builds on: the
domain entities, the `PaymentProcessor` SPI, the normalized event vocabulary, and
the webhook idempotency guard. The scaffold has a thin version of a few of these;
SPEC §2.1 defines the complete set. Nothing downstream can be finished until this
is locked.

## What Changes
- **Money** — add arithmetic (`plus`, `minus`, `multiply`, `allocate`), a
  currency-mismatch guard exception, zero/negative helpers, ISO-4217 validation.
- **PayCustomer** — add `email`, `name`, `currency`, `metadata` (JSON column).
- **PayPaymentMethod** — new entity (`type`, `brand`, `last4`, `expMonth`,
  `expYear`, `isDefault`, FK to customer).
- **PayCharge** — replace ad-hoc status with the full `ChargeStatus` enum
  (`REQUIRES_ACTION`, `SUCCEEDED`, `FAILED`, `REFUNDED`, `PARTIALLY_REFUNDED`);
  add `failureCode`, `failureMessage`, `paymentMethod` FK, `clientSecret`
  (transient, for SCA).
- **PaySubscription** — full `SubscriptionStatus` enum, `currentPeriodStart/End`,
  `cancelAtPeriodEnd`, `trialEndsAt`, `priceId`, `quantity`.
- **PayInvoice** — new entity.
- **PayPrice** — new entity: local cache of a processor price
  (`processor`, `processorId` unique, `productId`, `unitAmount` as `Money`,
  `interval` (`MONTH`/`YEAR`/`WEEK`/`DAY`/`ONE_TIME`), `intervalCount`,
  `nickname`, `active`, `syncedAt`). Written by `syncPrice`; read for price
  display and the admin MRR figure without re-calling the processor.
- **PayWebhookEventLog** — new entity; unique index on `(processor,
  processorEventId)` is the idempotency key; stores raw `payload`.
- **Entity ids** — UUIDv7 via Hibernate `@UuidGenerator(style = TIME)` on every
  entity, for index locality.
- **PaymentProcessor** — extend the SPI: `createSetupIntent`,
  `retrievePaymentMethod`, `syncPrice` (now returns *and persists* a `PayPrice`),
  `listInvoices`, plus an idempotency-key-carrying overload contract for mutating
  calls. Add subscription operations `resume`, `pause` / `unpause`, and quantity
  change.
- **Persistence contract** — every mutating SPI method (`createCustomer`,
  `charge`, `refund`, `subscribe`, `cancelSubscription`, `swapPlan`, `resume`,
  `pause`, `createSetupIntent`) upserts its entity via the repositories and
  returns the managed instance. No caller is expected to `save()` afterwards.
- **PaySubscription** — add an `onGracePeriod(Instant now)` helper
  (`cancelAtPeriodEnd && currentPeriodEnd > now`) and `PAUSED` handling.
- **Raw webhook escape hatch** — `PayEventDispatcher` always also publishes a
  `PayRawWebhookEvent` (processor, type string, payload) so consumers can react
  to events the library does not normalize.
- **Money** — currency-exponent aware: `toMajorUnits()`, `format(Locale)`,
  `allocate` correct for zero-decimal (JPY) and 3-decimal (BHD) currencies.
- **Email abstraction is NOT defined here** — `PayEmailSender` / `PayEmail` land
  in the new `pay-mail` module (`add-billing-notifications`). `pay-core` stays
  free of mail concerns.
- **WebhookIdempotencyGuard** — interface + JPA-backed implementation over
  `PayWebhookEventLog`.
- **Domain events** — keep `PayChargeEvent` / `PaySubscriptionEvent`; add
  `PayInvoiceEvent`, `PayPaymentMethodEvent`. Extend `PayWebhookEvent.Type` to
  cover the full catalog.
- **Exceptions** — introduce `PayProcessorException` (base, carries `processor` +
  raw error code), `PayCardDeclinedException`, `PayInvalidWebhookSignatureException`,
  `PayCustomerNotFoundException`. Retire `InvalidWebhookException` /
  `StripeOperationException` naming.
- **Repositories** — one Spring Data JPA repository per entity, interfaces only.
- **PayEventDispatcher** — route the full event catalog; look entities up via the
  new repositories; no-op + log for unknown ids.

## Impact
- Affected specs: `payments-core` (new)
- Affected code: all of `pay-core/src/main/java/dev/payspring/core/**`, new
  `webhook/` and expanded `exception/` packages, `pay-core/build.gradle.kts`
  (add `hibernate-core` compileOnly for `@JdbcTypeCode`, `jakarta.validation-api`)
- **BREAKING** for the scaffold's `pay-stripe` and `pay-autoconfigure` — they are
  rebuilt against the new SPI in their own changes.
- The `PaymentProcessorRegistry` and `FakePaymentProcessor` are split into
  `add-payment-processor-registry` and `add-fake-processor` (both also in
  `pay-core`), sequenced immediately after this change.
