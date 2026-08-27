## 1. Money value type
- [ ] 1.1 Make `Money` an immutable value object: `long minorUnits`, `Currency currency`, static `of(long, String)` / `of(long, Currency)` / `zero(Currency)`
- [ ] 1.2 Add `plus`, `minus`, `multiply(long)`, `multiply(BigDecimal, RoundingMode)`, `negate`, `isZero`, `isNegative`, `abs`
- [ ] 1.3 Add `allocate(int n)` and `allocate(long... ratios)` returning remainderless splits (banker-safe)
- [ ] 1.4 Throw `CurrencyMismatchException` (extends `PayException`) on cross-currency `plus`/`minus`/compare
- [ ] 1.5 Reject unknown ISO-4217 codes in the factory with `IllegalArgumentException`
- [ ] 1.6 `equals`/`hashCode`/`toString` (`"USD 12.34"`); JPA-mapped via `@Embeddable` or a `AttributeConverter` pair (`*_cents` BIGINT + `*_currency` VARCHAR(3))
- [ ] 1.7 Currency-exponent aware: `toMajorUnits()` returns `BigDecimal` scaled to `currency.getDefaultFractionDigits()`; `format(Locale)` for display; `allocate` correct for JPY (0) and BHD (3)
- [ ] 1.8 Unit tests: arithmetic, allocation sums to original for USD/JPY/BHD, mismatch throws, rounding, `toMajorUnits`/`format`

## 2. Entities
- [ ] 2.1 `PayCustomer`: add `email`, `name`, `currency` (nullable), `metadata` (`Map<String,String>` via `@JdbcTypeCode(SqlTypes.JSON)`); keep `ownerType`/`ownerId`/`processor`/`processorId` + unique `(processor, processorId)`
- [ ] 2.2 `PayPaymentMethod`: `id` UUID, `@ManyToOne PayCustomer` (FK cascade delete), `processor`, `processorId` (unique per processor), `type` enum (`CARD`, `BANK_ACCOUNT`, `OTHER`), `brand`, `last4`, `expMonth`, `expYear`, `isDefault`, `createdAt`
- [ ] 2.3 `PayCharge`: `ChargeStatus` enum (`REQUIRES_ACTION`, `SUCCEEDED`, `FAILED`, `REFUNDED`, `PARTIALLY_REFUNDED`); `Money amount`, `Money amountRefunded`, `failureCode`, `failureMessage`, `@ManyToOne PayPaymentMethod` (nullable), `@transient String clientSecret`; `applyRefund(Money)` keeps status consistent
- [ ] 2.4 `PaySubscription`: `SubscriptionStatus` enum (`TRIALING`, `ACTIVE`, `PAST_DUE`, `CANCELED`, `UNPAID`, `INCOMPLETE`, `INCOMPLETE_EXPIRED`, `PAUSED`); `priceId`, `quantity` (default 1), `currentPeriodStart`, `currentPeriodEnd`, `trialEndsAt`, `cancelAtPeriodEnd`, `endedAt`
- [ ] 2.5 `PayInvoice`: `id`, `@ManyToOne PayCustomer` (RESTRICT), `@ManyToOne PaySubscription` (nullable), `processorId` (unique), `status`, `Money amountDue`, `Money amountPaid`, `hostedInvoiceUrl`, `periodStart`, `periodEnd`, `createdAt`
- [ ] 2.6 `PayWebhookEventLog`: `id`, `processor`, `processorEventId`, unique index `(processor, processorEventId)`, `type`, `receivedAt`, `processedAt` (nullable), `payload` (`text`/`jsonb`)
- [ ] 2.7 `PayPrice`: `id`, `processor`, `processorId` (unique per processor), `productId`, `Money unitAmount`, `PriceInterval interval` (`MONTH`/`YEAR`/`WEEK`/`DAY`/`ONE_TIME`), `intervalCount` (default 1), `nickname`, `active`, `syncedAt`
- [ ] 2.8 All entities: UUID PK via `@UuidGenerator(style = TIME)` (UUIDv7), `protected` no-arg ctor for JPA, hand-written accessors, Javadoc on the class and every non-obvious field
- [ ] 2.9 `equals`/`hashCode` based on id only, null-id safe

## 3. Processor SPI
- [ ] 3.1 Extend `PaymentProcessor`: `PayCustomer updateCustomer(PayCustomer, CustomerParams)`, `SetupIntentResult createSetupIntent(PayCustomer)`, `PayPaymentMethod retrievePaymentMethod(String processorId)`, `PayPrice syncPrice(String priceId)` (persists a `PayPrice` upsert and returns it), `List<PayInvoice> listInvoices(PayCustomer)`
- [ ] 3.2 Add subscription ops: `PaySubscription resume(PaySubscription)`, `PaySubscription pause(PaySubscription)`, `PaySubscription unpause(PaySubscription)`, `PaySubscription changeQuantity(PaySubscription, long quantity)`
- [ ] 3.3 Add an `IdempotencyKey` param type (or `String idempotencyKey` arg) to `charge`, `refund`, `subscribe`, `createCustomer`; document the deterministic-key contract in Javadoc
- [ ] 3.4 Define result carriers as records: `SetupIntentResult(String clientSecret, String processorId)`. Price data is the `PayPrice` **entity** (§2.7), not a transient DTO.
- [ ] 3.5 Param records get Bean Validation annotations (`@NotBlank ownerId`, `@Positive amount`, etc.)
- [ ] 3.6 **Persistence contract:** Javadoc on the SPI states that every mutating method upserts and returns a managed entity; add an SPI test-kit assertion (contract test base class) enforcing "after `subscribe`, `repo.findByProcessorId(...)` is present"

## 3a. Subscription helpers
- [ ] 3a.1 `PaySubscription.onGracePeriod(Instant now)` = `cancelAtPeriodEnd && currentPeriodEnd != null && currentPeriodEnd.isAfter(now)`
- [ ] 3a.2 `PaySubscription.onTrial(Instant now)`, `active()`, `canceled()` convenience predicates
- [ ] 3a.3 `PAUSED` status transitions handled in `mapStatus` consumers

## 4. Webhook idempotency
- [ ] 4.1 `WebhookIdempotencyGuard` interface: `boolean alreadyProcessed(String processor, String eventId)`, `void markReceived(String processor, String eventId, String type, String payload)`, `void markProcessed(String processor, String eventId)`
- [ ] 4.2 `JpaWebhookIdempotencyGuard` implementation over `PayWebhookEventLogRepository`; `markReceived` relies on the unique constraint — catch the constraint violation and return "already processed"
- [ ] 4.3 Unit test with an in-memory fake + an integration test in `add-payments-autoconfigure` against Testcontainers Postgres

## 5. Events
- [ ] 5.1 Extend `PayWebhookEvent.Type` to the full catalog: add `CHARGE_DISPUTE_CREATED`, `PAYMENT_METHOD_ATTACHED`, `PAYMENT_METHOD_DETACHED`, `INVOICE_PAID`, `INVOICE_PAYMENT_FAILED`, `INVOICE_FINALIZED`, `CUSTOMER_UPDATED`, `CUSTOMER_DELETED`
- [ ] 5.2 Add `PayInvoiceEvent(source, PayInvoice, PayWebhookEvent.Type)` and `PayPaymentMethodEvent(source, PayPaymentMethod, PayWebhookEvent.Type)` (both extend `ApplicationEvent`)
- [ ] 5.3 Add `PayRawWebhookEvent(source, String processor, String rawType, String payloadJson, Instant occurredAt)` — always published for every received webhook, before the typed event
- [ ] 5.4 `PayEventDispatcher.dispatch` publishes `PayRawWebhookEvent` unconditionally, then routes known `Type`s to exactly one typed publish; `UNKNOWN` logs at debug and publishes no typed event
- [ ] 5.5 Dispatcher resolves entities via repositories; missing entity logs a warning and does not throw (the sync writer in `add-webhook-state-sync` is what creates the row)

## 6. Exceptions
- [ ] 6.1 `PayException` (base unchecked) → `PayProcessorException(String processor, String rawCode, String message, Throwable)` 
- [ ] 6.2 `PayCardDeclinedException extends PayProcessorException` (carries decline code)
- [ ] 6.3 `PayInvalidWebhookSignatureException extends PayException`
- [ ] 6.4 `PayCustomerNotFoundException extends PayException`
- [ ] 6.5 `CurrencyMismatchException extends PayException`
- [ ] 6.6 Remove `InvalidWebhookException` and `StripeOperationException` names (the latter moves to `pay-stripe` as an internal detail only if needed)

## 7. Repositories
- [ ] 7.1 `PayCustomerRepository` (`findByOwnerTypeAndOwnerIdAndProcessor`, `findByProcessorAndProcessorId`)
- [ ] 7.2 `PayChargeRepository`, `PaySubscriptionRepository`, `PayPaymentMethodRepository`, `PayInvoiceRepository`, `PayPriceRepository`, `PayWebhookEventLogRepository` — each with the `findByProcessorId` / uniqueness lookups the dispatcher, guard, and price display need (`PaySubscriptionRepository.countByStatus`, `PayPriceRepository.findByProcessorAndProcessorId`)
- [ ] 7.3 No native string-concatenation queries anywhere (SPEC §8)

## 8. Build & verify
- [ ] 8.1 `pay-core/build.gradle.kts`: add `compileOnly("org.hibernate.orm:hibernate-core")` (for `@JdbcTypeCode`), `api("jakarta.validation:jakarta.validation-api")`; confirm no `org.springframework.boot` dependency
- [ ] 8.2 Unit tests give ≥80% line coverage for `pay-core`
- [ ] 8.3 `./gradlew :pay-core:build` green
- [ ] 8.4 `openspec validate --strict` passes
