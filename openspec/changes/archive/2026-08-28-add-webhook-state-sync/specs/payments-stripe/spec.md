## ADDED Requirements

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
