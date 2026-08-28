# payments-stripe Specification

## Purpose
The Stripe adapter (`pay-stripe`) — the only place `com.stripe.*` is referenced — implementing `PaymentProcessor` on `stripe-java` 33.x through an injected `StripeClient`, plus the single Stripe-object→entity sync mapper and raw-body webhook signature verification.

## Requirements

### Requirement: SDK isolation via an injected client
`com.stripe.*` types SHALL appear only within the `pay-stripe` module. No public
method signature of `pay-stripe` SHALL expose a Stripe SDK type; all return and
parameter types SHALL be `pay-core` types. `StripeProcessor` SHALL use an
injected `StripeClient` instance and SHALL NOT assign any `com.stripe.Stripe.*`
static field.

#### Scenario: API surface review
- **WHEN** every `public` method of `dev.payspring.stripe.*` is inspected
- **THEN** no parameter or return type resolves to a `com.stripe.*` class

#### Scenario: No global SDK state
- **WHEN** the `pay-stripe` source is searched for `Stripe.apiKey` / `Stripe.setAppInfo` / other `com.stripe.Stripe` static assignment
- **THEN** there are no matches; all configuration flows through the `StripeClient` builder

### Requirement: Full PaymentProcessor implementation against the live SDK
`StripeProcessor` SHALL implement every `PaymentProcessor` method — including
`resume`, `pause`, `unpause`, `changeQuantity` — with a real `stripe-java` call as
defined in SPEC §4, with no placeholder or stubbed branch. Every mutating method
SHALL persist its entity via `StripeSyncMapper` and return the managed instance.

#### Scenario: Customer → charge → refund lifecycle
- **WHEN** `createCustomer`, then `charge`, then a full `refund` are invoked
- **THEN** a Stripe Customer, PaymentIntent, and Refund are created
- **AND** the returned `PayCharge` ends in status `REFUNDED`
- **AND** `PayChargeRepository.findByProcessorId(...)` returns that row with the refund applied

#### Scenario: Subscribe → swap → cancel lifecycle
- **WHEN** `subscribe`, then `swapPlan`, then `cancelSubscription(atPeriodEnd=false)` are invoked
- **THEN** the Stripe Subscription is created with `payment_behavior=default_incomplete`, its item price is replaced with prorations, and it is cancelled
- **AND** the returned `PaySubscription` ends in status `CANCELED` with `endedAt` set
- **AND** the local `PaySubscription` row reflects each step

#### Scenario: Resume within the grace period
- **WHEN** a subscription with `cancelAtPeriodEnd = true` and a future period end is passed to `resume`
- **THEN** Stripe is updated with `cancel_at_period_end = false`
- **AND** the local row's `cancelAtPeriodEnd` becomes false and status stays `ACTIVE`

### Requirement: One mapping via StripeSyncMapper
`StripeSyncMapper` SHALL be the only place a Stripe `Subscription`, `Charge`/
`PaymentIntent`, `Invoice`, or `PaymentMethod` is translated into an upsert of the
corresponding `pay-core` entity. Both the mutating SPI methods and the
webhook-driven sync path SHALL use it. When the owning `PayCustomer` cannot be
resolved, it SHALL log and skip rather than throw.

#### Scenario: Webhook and API produce the same row shape
- **WHEN** a subscription is created via `subscribe` and later updated via a `customer.subscription.updated` webhook
- **THEN** both writes go through `StripeSyncMapper.upsertSubscription`
- **AND** the persisted field set is identical in structure

### Requirement: SCA-aware charge result
When Stripe returns a PaymentIntent requiring additional authentication, `charge`
SHALL return a `PayCharge` with status `REQUIRES_ACTION` and a populated transient
`clientSecret`. `charge` SHALL NOT attempt server-side 3-D Secure.

#### Scenario: PaymentIntent needs authentication
- **WHEN** Stripe responds with PI status `requires_action`
- **THEN** the returned `PayCharge` has status `REQUIRES_ACTION`
- **AND** `clientSecret` is non-null

#### Scenario: Card declined
- **WHEN** Stripe responds with a `card_declined` error
- **THEN** a `PayCardDeclinedException` is thrown carrying the decline code

### Requirement: Write idempotency
Every mutating call (`createCustomer`, `charge`, `refund`, `subscribe`) SHALL
forward the caller-supplied idempotency key to Stripe via `RequestOptions`. Read
calls SHALL NOT send an idempotency key.

#### Scenario: Repeated charge with the same key
- **WHEN** `charge` is invoked twice with identical parameters and the same idempotency key
- **THEN** the second call sends the same `Idempotency-Key` header
- **AND** Stripe returns the original PaymentIntent rather than creating a second

### Requirement: Webhook signature verification without body mutation
`StripeWebhookVerifier` SHALL verify the raw request body against the configured
webhook secret using `Webhook.constructEvent`, and SHALL throw
`PayInvalidWebhookSignatureException` on failure. The raw body SHALL NOT be
parsed or re-serialized before verification.

#### Scenario: Valid signature
- **WHEN** a body with a correct `Stripe-Signature` is verified
- **THEN** a `com.stripe.model.Event` is returned

#### Scenario: Tampered body
- **WHEN** the body is altered after the signature was computed
- **THEN** `PayInvalidWebhookSignatureException` is thrown

#### Scenario: Missing secret
- **WHEN** the verifier is constructed with a blank webhook secret
- **THEN** construction fails fast with an actionable exception

### Requirement: Full webhook catalog mapping
`StripeEventMapper` SHALL map every event type in SPEC §4.4 to a
`PayWebhookEvent` with the correct normalized `Type` and the object id(s) the
dispatcher needs. Object-id extraction SHALL fall back to raw-JSON parsing when
the typed deserializer yields nothing. Unrecognized types SHALL map to
`Type.UNKNOWN`.

#### Scenario: Newer API version payload
- **WHEN** an event whose data object the pinned SDK cannot type-deserialize arrives
- **THEN** the mapper extracts the object `id` from the raw JSON
- **AND** returns a fully populated `PayWebhookEvent`

#### Scenario: charge.refunded carries the PaymentIntent reference
- **WHEN** a `charge.refunded` event is mapped
- **THEN** `rawData` contains the associated PaymentIntent id used by the dispatcher

### Requirement: Exhaustive error translation
`StripeErrorTranslator` SHALL map `CardException` to
`PayCardDeclinedException` and `RateLimitException`, `ApiConnectionException`,
`InvalidRequestException`, `AuthenticationException`, and generic `ApiException`
to `PayProcessorException` carrying `"stripe"` and the raw provider code. Every
`catch (StripeException)` in `StripeProcessor` SHALL route through it.

#### Scenario: Rate limit
- **WHEN** Stripe returns HTTP 429
- **THEN** a `PayProcessorException` is thrown with `getProcessor() == "stripe"` and the raw code preserved

### Requirement: Consistent owner-metadata encoding
`StripeIdMapper` SHALL be the single implementation of encoding
(`ownerType`, `ownerId`) into Stripe customer metadata and reading it back, used
by customer creation, updates, and webhook customer resolution.

#### Scenario: Round trip
- **WHEN** a customer is created for `("Team", "42")` and later read back from Stripe metadata
- **THEN** the decoded owner reference equals `("Team", "42")`

### Requirement: Deterministic tests without secrets
The `pay-stripe` test suite SHALL pass in CI without any Stripe credentials by
replaying WireMock fixtures, and SHALL additionally run a live smoke test when
`STRIPE_TEST_API_KEY` is present. No test SHALL be annotated `@Disabled`.

#### Scenario: Secret-less PR build
- **WHEN** `./gradlew :pay-stripe:test` runs with no `STRIPE_TEST_API_KEY`
- **THEN** all fixture-backed tests execute and pass
- **AND** the live smoke test is skipped via a condition, not disabled

### Requirement: StripeStateSynchronizer covers the billing event catalog
`pay-stripe` SHALL provide `StripeStateSynchronizer implements
PayStateSynchronizer` that, for each SPEC §4.4 event type, fetches the
authoritative Stripe object by id and upserts the matching `pay-core` entity via
`StripeSyncMapper`. Types with no local model SHALL return `SKIPPED_UNMAPPED`.

#### Scenario: Subscription lifecycle events
- **WHEN** `customer.subscription.created`, `.updated`, `.deleted`, and `.trial_will_end` are synced
- **THEN** the local `PaySubscription` reflects status, period, quantity, price, `cancelAtPeriodEnd`, `trialEndsAt`, and `endedAt` after each

#### Scenario: Dispute event
- **WHEN** `charge.dispute.created` is synced
- **THEN** the local `PayCharge` is updated (status/flag) without deleting it

#### Scenario: Customer deleted on Stripe
- **WHEN** `customer.deleted` is synced
- **THEN** the local `PayCustomer` processor link is cleared or flagged
- **AND** related `PayCharge` / `PayInvoice` rows are retained

### Requirement: One mapper shared with the SPI
`StripeStateSynchronizer` SHALL upsert only through `StripeSyncMapper`, the same
class the mutating `PaymentProcessor` methods use. There SHALL be no second
Stripe-object-to-entity mapping in the codebase.

#### Scenario: Field parity
- **WHEN** a `PaySubscription` is created by `subscribe()` and later updated by a webhook sync
- **THEN** both paths set the same fields through `StripeSyncMapper.upsertSubscription`

### Requirement: Stripe Checkout and Portal via the SDK
`StripeProcessor` SHALL implement `createCheckoutSession` via
`com.stripe.model.checkout.Session.create` and `createBillingPortalSession` via
`com.stripe.model.billingportal.Session.create`, passing owner metadata through
`StripeIdMapper` and an idempotency key on checkout creation.

#### Scenario: Checkout session forwards owner metadata and idempotency key
- **WHEN** `createCheckoutSession` is called twice with the same `clientReferenceId`
- **THEN** both calls send the same `Idempotency-Key`
- **AND** the created session metadata encodes the `PayCustomer` owner reference

### Requirement: Checkout webhook types mapped
`StripeEventMapper` SHALL map `checkout.session.completed`,
`checkout.session.async_payment_succeeded`, and
`checkout.session.async_payment_failed`, carrying the session id plus any
resulting subscription / payment-intent / customer ids in `rawData`.

#### Scenario: Completed session carries downstream ids
- **WHEN** a `checkout.session.completed` event for a subscription is mapped
- **THEN** `rawData` includes the checkout session id, the subscription id, and the customer id
