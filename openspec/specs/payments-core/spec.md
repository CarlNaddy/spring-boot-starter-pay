# payments-core Specification

## Purpose
The processor-agnostic core of the payments starter (`pay-core`): the JPA entities, the `PaymentProcessor` SPI and `PaymentProcessorRegistry`, normalized domain events, the `Money` value type, and the webhook idempotency / state-synchronizer contracts — with no Spring Boot dependency.

## Requirements

### Requirement: No Spring Boot dependency
The `pay-core` module SHALL depend only on `spring-context`, `spring-data-jpa`
(API), `jakarta.persistence-api`, `jakarta.validation-api`, and `slf4j-api`. It
SHALL NOT declare any `org.springframework.boot` dependency.

#### Scenario: Dependency audit
- **WHEN** the resolved compile and runtime classpath of `pay-core` is inspected
- **THEN** no artifact with group `org.springframework.boot` is present

### Requirement: Money value type with exact, currency-exponent-aware arithmetic
The system SHALL provide an immutable `Money` type holding an integer minor-unit
amount and an ISO-4217 `Currency`, supporting `plus`, `minus`, `multiply`,
`negate`, `allocate`, sign/zero queries, `toMajorUnits()`, and `format(Locale)`,
with no floating-point representation. `toMajorUnits` and `allocate` SHALL respect
the currency's default fraction digits (0 for JPY, 3 for BHD).

#### Scenario: Same-currency addition
- **WHEN** `Money.of(500, "USD").plus(Money.of(250, "USD"))` is evaluated
- **THEN** the result equals `Money.of(750, "USD")`

#### Scenario: Cross-currency operation is rejected
- **WHEN** `Money.of(500, "USD").plus(Money.of(250, "EUR"))` is evaluated
- **THEN** a `CurrencyMismatchException` is thrown

#### Scenario: Allocation is remainderless
- **WHEN** `Money.of(1000, "USD").allocate(3)` is evaluated
- **THEN** the result is `[334, 333, 333]` cents
- **AND** the parts sum exactly to the original amount

#### Scenario: Zero-decimal currency
- **WHEN** `Money.of(1000, "JPY").toMajorUnits()` is evaluated
- **THEN** the result is `1000` (not `10.00`)

#### Scenario: Unknown currency code
- **WHEN** `Money.of(100, "XYZ")` is evaluated
- **THEN** an `IllegalArgumentException` is thrown

### Requirement: Polymorphic customer ownership
`PayCustomer` SHALL identify its owner by an (`ownerType`, `ownerId`) string pair
rather than a foreign key to any concrete user entity, and SHALL carry `email`,
`name`, optional `currency`, and a string-keyed `metadata` map persisted as JSON.
The pair (`processor`, `processorId`) SHALL be unique.

#### Scenario: Two apps with different user key types
- **WHEN** one app stores `ownerId` as a UUID string and another as a numeric string
- **THEN** both persist and look up `PayCustomer` rows without schema change

#### Scenario: Duplicate processor id rejected
- **WHEN** a second `PayCustomer` is saved with the same `(processor, processorId)`
- **THEN** the database unique constraint rejects the insert

### Requirement: Charge lifecycle model
`PayCharge` SHALL represent a charge with a `ChargeStatus` of `REQUIRES_ACTION`,
`SUCCEEDED`, `FAILED`, `REFUNDED`, or `PARTIALLY_REFUNDED`, an `amount` and
`amountRefunded` as `Money`, optional `failureCode` / `failureMessage`, an
optional payment-method reference, and a transient `clientSecret` used only for
SCA follow-up.

#### Scenario: Partial refund transitions status
- **WHEN** `applyRefund` is called with less than the full charge amount
- **THEN** the status becomes `PARTIALLY_REFUNDED`
- **AND** `amountRefunded` reflects the cumulative refunded total

#### Scenario: Full refund transitions status
- **WHEN** cumulative refunds reach the charge amount
- **THEN** the status becomes `REFUNDED`

### Requirement: Subscription lifecycle model
`PaySubscription` SHALL carry a `SubscriptionStatus` of `TRIALING`, `ACTIVE`,
`PAST_DUE`, `CANCELED`, `UNPAID`, `INCOMPLETE`, `INCOMPLETE_EXPIRED`, or `PAUSED`,
plus `priceId`, `quantity`, `currentPeriodStart`, `currentPeriodEnd`,
`trialEndsAt`, `cancelAtPeriodEnd`, and `endedAt`.

#### Scenario: Cancel at period end
- **WHEN** a subscription is cancelled with `atPeriodEnd = true`
- **THEN** `cancelAtPeriodEnd` is `true` and `status` remains `ACTIVE`

#### Scenario: Immediate cancel
- **WHEN** a subscription is cancelled with `atPeriodEnd = false`
- **THEN** `status` becomes `CANCELED` and `endedAt` is set

### Requirement: Payment method and invoice models
The system SHALL provide `PayPaymentMethod` (`type`, `brand`, `last4`,
`expMonth`, `expYear`, `isDefault`, customer FK) and `PayInvoice` (`status`,
`amountDue`, `amountPaid`, `hostedInvoiceUrl`, `periodStart`, `periodEnd`,
customer FK, nullable subscription FK), each with a unique `processorId`.

#### Scenario: Default payment method is singular per customer
- **WHEN** a second payment method for a customer is marked `isDefault = true`
- **THEN** the application layer clears the flag on the previous default
- **AND** at most one row per customer has `isDefault = true`

### Requirement: Local price cache
The system SHALL provide `PayPrice` (`processor`, unique `processorId`,
`productId`, `unitAmount` as `Money`, `interval`, `intervalCount`, `nickname`,
`active`, `syncedAt`). `syncPrice` SHALL upsert and return a `PayPrice`, so price
display and reporting never require a live processor call.

#### Scenario: syncPrice persists
- **WHEN** `syncPrice("price_pro_monthly")` is called
- **THEN** a `PayPrice` row for that `processorId` exists with the amount and interval
- **AND** calling it again updates the same row and refreshes `syncedAt`

### Requirement: UUIDv7 entity ids
Every entity id SHALL be a UUID generated with Hibernate
`@UuidGenerator(style = TIME)` (time-ordered / UUIDv7).

#### Scenario: Ids are time-ordered
- **WHEN** two entities of the same type are persisted a moment apart
- **THEN** the later id sorts after the earlier id

### Requirement: Webhook idempotency guard
The system SHALL provide `WebhookIdempotencyGuard` backed by `PayWebhookEventLog`,
where the unique `(processor, processorEventId)` index is the deduplication key.
`markReceived` SHALL report "already processed" when the row already exists rather
than raising an error.

#### Scenario: Duplicate delivery
- **WHEN** `markReceived` is called twice for the same `(processor, eventId)`
- **THEN** the first call returns not-yet-processed
- **AND** the second call reports already-received without throwing

#### Scenario: Concurrent first delivery
- **WHEN** two threads call `markReceived` for the same new `(processor, eventId)`
- **THEN** exactly one succeeds as the first writer
- **AND** the other observes already-received via the caught constraint violation

### Requirement: Processor-agnostic SPI covering the full method table
`PaymentProcessor` SHALL declare `name`, `createCustomer`, `findOrCreateCustomer`,
`updateCustomer`, `charge`, `refund`, `subscribe`, `cancelSubscription`,
`swapPlan`, `resume`, `pause`, `unpause`, `changeQuantity`, `createSetupIntent`,
`retrievePaymentMethod`, `syncPrice` (returns a persisted `PayPrice`),
`listInvoices`, and `parseWebhook`. Mutating calls (`createCustomer`, `charge`,
`refund`, `subscribe`) SHALL accept a caller-supplied idempotency key.

#### Scenario: Retried application call does not double-charge
- **WHEN** the same `charge` call is issued twice with the same idempotency key
- **THEN** the adapter forwards the key to the processor
- **AND** the processor returns the original charge rather than creating a second

#### Scenario: Consumer never imports a processor SDK type
- **WHEN** host application code is compiled against `pay-core` only
- **THEN** every `PaymentProcessor` parameter and return type resolves within
  `dev.payspring.core.*`

### Requirement: Every mutating operation persists a local row
Each mutating `PaymentProcessor` method (`createCustomer`, `charge`, `refund`,
`subscribe`, `cancelSubscription`, `swapPlan`, `resume`, `pause`, `unpause`,
`changeQuantity`, `createSetupIntent`) SHALL upsert its entity through the
`pay-core` repositories and return the managed instance. A caller SHALL NOT need
to save anything afterwards.

#### Scenario: Subscribe leaves a queryable row
- **WHEN** `subscribe` returns a `PaySubscription`
- **THEN** `PaySubscriptionRepository.findByProcessorId(sub.processorId)` is present
- **AND** it reflects the returned status, price, and period

#### Scenario: Refund updates the stored charge
- **WHEN** `refund` is called for a persisted `PayCharge`
- **THEN** the stored row's `amountRefunded` and `status` are updated in place

### Requirement: Subscription state helpers
`PaySubscription` SHALL expose `onGracePeriod(Instant)`, `onTrial(Instant)`,
`active()`, and `canceled()` derived predicates, and SHALL support a `PAUSED`
status.

#### Scenario: Grace period after cancel-at-period-end
- **WHEN** a subscription has `cancelAtPeriodEnd = true` and `currentPeriodEnd` in the future
- **THEN** `onGracePeriod(now)` is true and `active()` is true

#### Scenario: Grace period elapsed
- **WHEN** `currentPeriodEnd` is in the past
- **THEN** `onGracePeriod(now)` is false

### Requirement: Normalized event vocabulary with a raw escape hatch
`PayWebhookEvent.Type` SHALL enumerate the full billing-relevant catalog (charge
succeeded/failed/refunded/disputed, payment-method attached/detached,
subscription created/updated/canceled/trial-will-end, invoice
paid/payment-failed/finalized, customer updated/deleted, plus `UNKNOWN`).
`PayEventDispatcher` SHALL publish a `PayRawWebhookEvent` for **every** received
webhook, then translate known types into exactly one of `PayChargeEvent`,
`PaySubscriptionEvent`, `PayInvoiceEvent`, or `PayPaymentMethodEvent`.

#### Scenario: Raw event always fires
- **WHEN** any webhook is dispatched, including an `UNKNOWN` type
- **THEN** a `PayRawWebhookEvent` carrying the processor, raw type string, and payload is published

#### Scenario: Unknown event type publishes no typed event
- **WHEN** the dispatcher receives a `PayWebhookEvent` of type `UNKNOWN`
- **THEN** after the raw event, no `PayChargeEvent`/`PaySubscriptionEvent`/`PayInvoiceEvent`/`PayPaymentMethodEvent` is published

#### Scenario: Event references an entity not stored locally
- **WHEN** a subscription webhook names a `processorId` with no local row
- **THEN** the dispatcher logs a warning and does not throw
- **AND** the state-sync writer (separate change) is responsible for creating the row

### Requirement: Processor-agnostic exception tree
The system SHALL provide `PayException` as the base, with `PayProcessorException`
(carrying `processor` and a raw provider error code), `PayCardDeclinedException`,
`PayInvalidWebhookSignatureException`, `PayCustomerNotFoundException`, and
`CurrencyMismatchException`. No exception type SHALL expose a provider SDK class
in its API.

#### Scenario: Card decline surfaces a stable type
- **WHEN** a `charge` fails because the card was declined
- **THEN** the caller catches `PayCardDeclinedException`
- **AND** `getProcessor()` and the raw decline code are available without importing the SDK

### Requirement: One repository per entity, no native concatenated queries
The system SHALL provide a Spring Data JPA repository interface for each entity,
exposing the lookups the dispatcher and idempotency guard require. No repository
SHALL use string-concatenated native SQL.

#### Scenario: Repository query review
- **WHEN** every `@Query` in `pay-core` is inspected
- **THEN** all are JPQL or parameterized native queries with bound parameters only

### Requirement: Payment processor registry
The system SHALL provide `PaymentProcessorRegistry` with `get(name)`,
`find(name)`, `getDefault()`, and `all()`, keyed case-insensitively on
`PaymentProcessor.name()`. `DefaultPaymentProcessorRegistry` SHALL reject
construction when two processors share a name.

#### Scenario: Single processor needs no default
- **WHEN** exactly one `PaymentProcessor` is registered and no default is configured
- **THEN** `getDefault()` returns that processor

#### Scenario: Ambiguous default
- **WHEN** two processors are registered and no default is configured
- **THEN** `getDefault()` throws, and the message lists both names and points to `pay.default-processor`

#### Scenario: Case-insensitive lookup
- **WHEN** a processor is registered as `stripe` and `find("STRIPE")` is called
- **THEN** it is returned

#### Scenario: Unknown name
- **WHEN** `get("paddle")` is called and no such processor is registered
- **THEN** a `NoSuchPaymentProcessorException` is thrown

### Requirement: Processor selection follows the customer
Operations on an existing `PayCustomer` SHALL use the processor named by
`PayCustomer.processor`. Only the creation of a new customer SHALL fall back to
`PaymentProcessorRegistry.getDefault()`.

#### Scenario: Existing customer on a non-default processor
- **WHEN** a `PayCustomer` has `processor = "fake"` while the default is `stripe`
- **THEN** `registry.forCustomer(customer)` returns the `fake` processor

### Requirement: Hosted Checkout session creation
`PaymentProcessor` SHALL provide `createCheckoutSession(PayCustomer,
CheckoutParams)` returning a `CheckoutSession` with a provider-hosted `url`.
`CheckoutParams` SHALL support `mode` (`PAYMENT`, `SUBSCRIPTION`, `SETUP`), line
items, success/cancel URLs (with configurable fallbacks), trial days, promotion
codes, a client reference id, and metadata. No card data SHALL pass through the
application.

#### Scenario: Subscription checkout
- **WHEN** `createCheckoutSession` is called with `mode=SUBSCRIPTION` and a price line item
- **THEN** a `CheckoutSession` with a non-null hosted `url` is returned

#### Scenario: Missing URLs with no default
- **WHEN** neither `CheckoutParams` nor `pay.checkout.default-*-url` provides success/cancel URLs
- **THEN** the call fails fast with an actionable message

#### Scenario: Setup mode needs no line items
- **WHEN** `mode=SETUP` and `lineItems` is empty
- **THEN** validation passes and a session for saving a card is created

### Requirement: Billing Portal session creation
`PaymentProcessor` SHALL provide `createBillingPortalSession(PayCustomer,
returnUrl)` returning a `BillingPortalSession` with a provider-hosted `url`, using
`pay.checkout.default-portal-return-url` when `returnUrl` is null.

#### Scenario: Portal session
- **WHEN** `createBillingPortalSession` is called for a known customer
- **THEN** a `BillingPortalSession` with a non-null `url` is returned

### Requirement: Checkout completion links results to the local customer
On `checkout.session.completed`, the state synchronizer SHALL attach the created
subscription, charge, and/or payment method to the local `PayCustomer`.

#### Scenario: Subscription checkout completes
- **WHEN** a `SUBSCRIPTION` checkout completes and its webhook is processed
- **THEN** a local `PaySubscription` exists, linked to the initiating `PayCustomer`

#### Scenario: Setup checkout completes
- **WHEN** a `SETUP` checkout completes
- **THEN** a local `PayPaymentMethod` is stored and marked default for the customer
