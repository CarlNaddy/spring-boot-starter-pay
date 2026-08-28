# fake-processor Specification

## Purpose
An in-memory `PaymentProcessor` shipped in `pay-core` that drives the full customer / charge / subscription / invoice lifecycle offline, so downstream applications can develop and test billing without a real provider, credentials, or network.

## Requirements

### Requirement: Offline PaymentProcessor implementation
`pay-core` SHALL provide `FakePaymentProcessor` (`name() == "fake"`) implementing
every `PaymentProcessor` method against the `pay-core` repositories only, with no
network access. It SHALL persist entities with the same status semantics as a real
processor.

#### Scenario: Full lifecycle with no network
- **WHEN** a test calls `findOrCreateCustomer`, `subscribe` (with a trial), `swapPlan`, then `cancelSubscription(atPeriodEnd=true)`
- **THEN** each returns a persisted entity
- **AND** the subscription is `TRIALING` then `ACTIVE`-with-`cancelAtPeriodEnd` with no external call

#### Scenario: Deterministic ids
- **WHEN** the fake processor generates processor ids
- **THEN** they follow a fixed `fake_*_<n>` pattern with no reliance on wall-clock or randomness

### Requirement: Failure and SCA triggers
`FakePaymentProcessor` SHALL expose `DECLINE_AMOUNT` and `ACTION_REQUIRED_AMOUNT`
constants that make `charge` raise `PayCardDeclinedException` or return a
`REQUIRES_ACTION` `PayCharge` with a fake `clientSecret` respectively.

#### Scenario: Simulated decline
- **WHEN** `charge` is called with `DECLINE_AMOUNT`
- **THEN** a `PayCardDeclinedException` is thrown and no `SUCCEEDED` charge row is created

#### Scenario: Simulated SCA
- **WHEN** `charge` is called with `ACTION_REQUIRED_AMOUNT`
- **THEN** the returned `PayCharge` is `REQUIRES_ACTION` with a non-null `clientSecret`

### Requirement: Signature-free webhooks for tests
`FakePaymentProcessor.parseWebhook` SHALL accept a plain JSON envelope
(`type`, `id`, `data`) with no signature and produce a valid `PayWebhookEvent`. A
`FakeWebhooks` helper SHALL build such envelopes.

#### Scenario: Emitting a cancel webhook in a test
- **WHEN** a test POSTs a `FakeWebhooks` `SUBSCRIPTION_CANCELED` envelope to `/pay/webhooks/fake`
- **THEN** the dispatcher publishes a `PaySubscriptionEvent`
- **AND** replaying the same envelope id returns `409`

### Requirement: Autoconfigured selection
The `FakePaymentProcessor` bean SHALL be registered when
`pay.default-processor=fake` or when `stripe-java` is absent from the classpath,
and SHALL join the `PaymentProcessorRegistry` like any other processor.

#### Scenario: No Stripe on the classpath
- **WHEN** an app depends on `pay-autoconfigure` but not `pay-stripe`
- **THEN** the only registered `PaymentProcessor` is `FakePaymentProcessor` and it is the registry default

#### Scenario: Fake selected despite Stripe present
- **WHEN** both processors are on the classpath and `pay.default-processor=fake`
- **THEN** `PaymentProcessorRegistry.getDefault()` returns the fake processor
