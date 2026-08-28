## ADDED Requirements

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
