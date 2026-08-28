## 1. Core seam
- [x] 1.1 `PayStateSynchronizer` interface in `dev.payspring.core.sync`: `SyncOutcome sync(PayWebhookEvent event)` where `SyncOutcome` = `CREATED | UPDATED | SKIPPED_STALE | SKIPPED_UNMAPPED | NOT_FOUND`
- [x] 1.2 Default no-op `NoOpStateSynchronizer` in `pay-core` so `pay-autoconfigure` always has a bean even with no processor that supports sync
- [x] 1.3 Map the `synced_at` column on `PayWebhookEventLog` and `last_event_at` on `PaySubscription` / `PayCharge` / `PayInvoice` / `PayPaymentMethod` / `PayCustomer` / `PayPrice` (the DDL for these nullable columns ships in `add-payments-autoconfigure`'s `V1`; this change only adds the entity fields + behaviour). If that change already merged without them, add a `V2` migration here.

## 2. Stripe synchronizer
- [x] 2.1 `StripeStateSynchronizer implements PayStateSynchronizer` in `pay-stripe`
- [x] 2.2 For each `PayWebhookEvent.Type`, retrieve the authoritative object from Stripe by id (the webhook `rawData` only carries ids) and call the matching `StripeSyncMapper.upsert*`
- [x] 2.3 Subscription: `customer.subscription.created/updated/deleted/trial_will_end` → `upsertSubscription` (status, `current_period_start/end`, `quantity`, `price_id`, `cancel_at_period_end`, `ended_at`, `trial_ends_at`)
- [x] 2.4 Charge: `payment_intent.succeeded/payment_failed/requires_action`, `charge.refunded`, `charge.dispute.created` → `upsertCharge` (status, `amount_refunded`, `failure_code/message`, card snapshot)
- [x] 2.5 Invoice: `invoice.paid/payment_failed/finalized` → `upsertInvoice`
- [x] 2.6 Payment method: `payment_method.attached/detached` → `upsertPaymentMethod` / mark removed; `customer.updated` → `upsertCustomer`; `customer.deleted` → soft handling (do not delete billing history)
- [x] 2.7 Unknown/irrelevant type → `SKIPPED_UNMAPPED`

## 3. Ordering / idempotency
- [x] 3.1 Before writing, compare `event.occurredAt()` with the row's `lastEventAt`; if `lastEventAt != null && occurredAt.isBefore(lastEventAt)` → `SKIPPED_STALE`, no write. On a write, set `lastEventAt = occurredAt`
- [x] 3.2 Upserts are keyed on `processorId`; concurrent syncs rely on the unique index + a caught constraint violation → retry as update
- [x] 3.3 Re-running `sync` for the same event id is safe (returns `UPDATED` with no net change or `SKIPPED_STALE`)

## 4. Webhook flow wiring (`pay-autoconfigure`)
- [x] 4.1 Inject `PayStateSynchronizer` into `PayWebhookController`
- [x] 4.2 Order: verify → `guard.markReceived` (`409` if dup) → `synchronizer.sync` → `dispatcher.dispatch` → `guard.markProcessed` + stamp `syncedAt`
- [x] 4.3 `sync` throwing an unexpected exception → `500` (log, provider retries), event NOT marked processed
- [x] 4.4 `SKIPPED_*` outcomes still proceed to dispatch and `200`
- [x] 4.5 A domain `@EventListener` throwing after a successful sync → still `200`, logged

## 5. Metrics
- [x] 5.1 Counter `pay.webhooks.synced` tags `type`, `processor`, `outcome`
- [x] 5.2 `pay.subscriptions.active` gauge now reflects sync-driven status changes

## 6. Tests
- [x] 6.1 `customer.subscription.updated` with a new price + period → local `PaySubscription` reflects both (Testcontainers Postgres)
- [x] 6.2 `customer.subscription.deleted` → status `CANCELED`, `endedAt` set
- [x] 6.3 `charge.refunded` → `amountRefunded` + status updated even though the app never called `refund()`
- [x] 6.4 Out-of-order delivery: an older event after a newer one → `SKIPPED_STALE`, state unchanged
- [x] 6.5 Webhook for an unknown `processorId` (customer never created locally) → `NOT_FOUND`, logged, `200`, dispatch still runs
- [x] 6.6 Replayed event id → `409`, sync not re-run
- [x] 6.7 Sync throws (Stripe retrieve fails) → `500`, event not marked processed

## 7. Verify
- [x] 7.1 `./gradlew :pay-stripe:build :pay-autoconfigure:build` green
- [x] 7.2 `openspec validate --strict` passes

## Note — section 6 tests

The sync-behaviour tests (6.1–6.7) run as fast unit tests: `StripeStateSynchronizerTest`
drives every branch against WireMock + in-memory repositories (subscription
create/update/delete, `charge.refunded` amount, out-of-order `SKIPPED_STALE`,
unknown-customer `NOT_FOUND`, unmapped, payment-method detach, `customer.updated`,
`customer.deleted` keeping history), and `PayWebhookControllerTest` covers the flow
wiring (sync-before-dispatch ordering, sync-failure `500` with the event left
unprocessed, `SKIPPED_*` still `200`, replay `409` skips sync). `PaymentsIntegrationTest`
exercises the real Spring context + PostgreSQL (in-process via `embedded-postgres`,
no Docker) end to end.
