## 1. Money value type
- [x] 1.1 Immutable `Money`: `long minorUnits`, `Currency`, `of(long,String)` / `of(long,Currency)` / `of(BigDecimal,String)` / `ofCents` / `zero(...)`
- [x] 1.2 `plus`, `minus`, `multiply(long)`, `multiply(BigDecimal,RoundingMode)`, `negate`, `abs`, `isZero`, `isNegative`, `isPositive`
- [x] 1.3 `allocate(int)` and `allocate(long...)` — Fowler-style remainderless split (leftover minor units handed to the leading parts)
- [x] 1.4 `CurrencyMismatchException extends PayException` on cross-currency `plus`/`minus`/`compareTo`
- [x] 1.5 Unknown ISO-4217 code → `IllegalArgumentException` in every factory
- [x] 1.6 `equals`/`hashCode`/`toString` (`"USD 12.99"`). `Money` stays a pure value object; entities store `*_cents` + `*_currency` columns and expose `Money` accessors (the "converter pair" option)
- [x] 1.7 `toMajorUnits()` scaled to `currency.getDefaultFractionDigits()`; `format(Locale)`; `allocate` correct for JPY (0) and BHD (3)
- [x] 1.8 `MoneyTest` — arithmetic, allocation sums to original for USD/JPY/BHD/negative, mismatch throws, unknown currency, `toMajorUnits`/`format`, `compareTo`, equality

## 2. Entities
- [x] 2.1 `PayCustomer`: + `email`, `name`, `currency`, `metadata` (`@JdbcTypeCode(SqlTypes.JSON)` `Map<String,String>`), `lastEventAt`; unique `(processor, processor_id)`
- [x] 2.2 `PayPaymentMethod` (new): `@ManyToOne PayCustomer`, `processor`, unique `processorId`, `PaymentMethodType` (`CARD`/`BANK_ACCOUNT`/`OTHER`), `brand`, `last4`, `expMonth`, `expYear`, `isDefault`
- [x] 2.3 `PayCharge`: `ChargeStatus` (`REQUIRES_ACTION`/`SUCCEEDED`/`FAILED`/`REFUNDED`/`PARTIALLY_REFUNDED`); `Money` amount/refunded via cents+currency, `failureCode`/`failureMessage`, `@ManyToOne PayPaymentMethod`, card snapshot cols, `metadata`, `@Transient clientSecret`; `applyRefund(Money)` sets `REFUNDED`/`PARTIALLY_REFUNDED`
- [x] 2.4 `PaySubscription`: full `SubscriptionStatus` incl. `PAUSED`/`INCOMPLETE_EXPIRED`; `+ currentPeriodStart`, `quantity` (default 1), `lastEventAt`
- [x] 2.5 `PayInvoice` (new): `@ManyToOne PayCustomer`, nullable `@ManyToOne PaySubscription`, unique `processorId`, `status`, `Money` amountDue/amountPaid, `hostedInvoiceUrl`, `periodStart`/`periodEnd`
- [x] 2.6 `PayWebhookEventLog` (new): unique `(processor, processor_event_id)`, `type`, `receivedAt`, `processedAt`, `syncedAt`, `payload` (`jsonb`); `markProcessed(Instant)`, `isProcessed()`
- [x] 2.7 `PayPrice` (new): unique `(processor, processor_id)`, `productId`, `Money unitAmount`, `PriceInterval` (`DAY`/`WEEK`/`MONTH`/`YEAR`/`ONE_TIME`), `intervalCount`, `nickname`, `active`, `syncedAt`
- [x] 2.8 All entities: `@Id @UuidGenerator(style = TIME)` (UUIDv7), `protected` no-arg ctor, hand-written accessors, class + field Javadoc
- [x] 2.9 `equals`/`hashCode` by id (identity while unsaved; stable class-based `hashCode`)

## 3. Processor SPI
- [x] 3.1 Extended `PaymentProcessor`: `updateCustomer`, `createSetupIntent` → `SetupIntentResult`, `retrievePaymentMethod`, `syncPrice` → persisted `PayPrice`, `listInvoices`
- [x] 3.2 `resume`, `pause`, `unpause`, `changeQuantity(long)`
- [x] 3.3 `IdempotencyKey` value type (record + `of(String...)` joining on `:`); accepted by `createCustomer`/`charge`/`refund`/`subscribe` with keyless `default` overloads; contract documented on the type + SPI Javadoc
- [x] 3.4 `SetupIntentResult(clientSecret, processorId)` record; price data is the `PayPrice` entity
- [x] 3.5 Param records annotated (`@NotBlank`, `@Email`, `@Positive`, `@NotNull`); `ChargeParams` compact ctor rejects non-positive amount
- [x] 3.6 Persistence contract stated in the SPI Javadoc (per-adapter enforcement via `add-payments-stripe` / `add-fake-processor` contract tests)

## 3a. Subscription helpers
- [x] 3a.1 `PaySubscription.onGracePeriod(Instant now)`
- [x] 3a.2 `onTrial(Instant)`, `active()`, `canceled()`
- [x] 3a.3 `PAUSED` in the enum; consumers map to/from it

## 4. Webhook idempotency
- [x] 4.1 `WebhookIdempotencyGuard` — `alreadyProcessed`, `markReceived` (returns `true` = first writer), `markProcessed`
- [x] 4.2 `JpaWebhookIdempotencyGuard` — `saveAndFlush` + caught `DataIntegrityViolationException` → `false`; `markReceived` in `REQUIRES_NEW`
- [x] 4.3 `JpaWebhookIdempotencyGuardTest` with a mocked repo (Testcontainers integration test belongs to `add-payments-autoconfigure`)

## 5. Events
- [x] 5.1 `PayWebhookEvent.Type` full catalog (+ dispute, payment-method attached/detached, invoice paid/failed/finalized, customer updated/deleted); id-key constants + `id(key)` accessor
- [x] 5.2 `PayInvoiceEvent`, `PayPaymentMethodEvent` (extend `ApplicationEvent`)
- [x] 5.3 `PayRawWebhookEvent(source, processor, processorEventId, rawType, payloadJson, occurredAt)`
- [x] 5.4 `PayEventDispatcher.dispatch(event, rawPayloadJson)` publishes the raw event first, then one typed event for known types; `CUSTOMER_*` / `UNKNOWN` → raw only
- [x] 5.5 Missing local row → warn, no typed event, no throw

## 6. Exceptions
- [x] 6.1 `PayException` (abstract, unchecked) → `PayProcessorException(processor, rawCode, message, cause)`
- [x] 6.2 `PayCardDeclinedException extends PayProcessorException` (`getDeclineCode()`)
- [x] 6.3 `PayInvalidWebhookSignatureException extends PayException`
- [x] 6.4 `PayCustomerNotFoundException extends PayException`
- [x] 6.5 `CurrencyMismatchException extends PayException`
- [x] 6.6 `InvalidWebhookException` deleted (`StripeOperationException` stays in `pay-stripe` until `add-payments-stripe` rewrites it)

## 7. Repositories
- [x] 7.1 `PayCustomerRepository` — `findByOwnerTypeAndOwnerIdAndProcessor`, `findByProcessorAndProcessorId`
- [x] 7.2 New: `PayPaymentMethodRepository` (`findDefaultForCustomer` @Query), `PayInvoiceRepository`, `PayPriceRepository` (`findByProcessorAndProcessorId`), `PayWebhookEventLogRepository`. `PaySubscriptionRepository.countByStatus`; `PayChargeRepository.findByStatusAndCreatedAtAfter`
- [x] 7.3 One `@Query` (JPQL, bound params) for the default-payment-method lookup; nothing string-concatenated

## 8. Build & verify
- [x] 8.1 `pay-core/build.gradle.kts`: `compileOnly` `hibernate-core`, `api` `jakarta.validation-api`; explicit jakarta versions dropped (BOM-managed); no `org.springframework.boot` dependency
- [x] 8.2 Unit tests → **89.5% line coverage** on `pay-core` (gate passes)
- [x] 8.3 `./gradlew :pay-core:build` green (incl. `jacocoTestCoverageVerification`, `spotlessCheck`)
- [x] 8.4 `openspec validate add-payments-core --strict` → valid

## Known breakage (expected — see the proposal's BREAKING note)
`pay-stripe`, `pay-autoconfigure`, `pay-starter`, and `samples:demo-app` do **not**
compile against the new SPI / removed `InvalidWebhookException` / changed
`PayEventDispatcher` ctor / `ChargeStatus` enum. They are rebuilt by
`add-payments-stripe` and `add-payments-autoconfigure`; merge the branches in
pipeline order. `./gradlew :pay-core:build` is green.
