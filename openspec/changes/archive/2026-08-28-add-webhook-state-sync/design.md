## Context
Without a writer, local tables drift from the processor the moment anything
changes outside an explicit API call the app makes (renewals, dunning, disputes,
dashboard edits, Smart Retries). Pay solves this by having webhooks call
`Model.sync(processor_object)`. We port that pattern.

## Goals / Non-Goals
- **Goals:** local `PaySubscription` / `PayCharge` / `PayInvoice` /
  `PayPaymentMethod` reflect processor state after every relevant webhook;
  idempotent and order-safe; one mapping shared with the mutating SPI methods.
- **Non-Goals:** a full historical audit of every change (the webhook event log
  keeps raw payloads for that); backfill/reconciliation jobs (a follow-up);
  syncing objects no entity models (coupons, tax rates).

## Decisions

### Decision: retrieve the authoritative object, don't trust the webhook payload
Webhook `rawData` in our model only carries ids. The synchronizer re-fetches the
object from Stripe (`Subscription.retrieve`, etc.) before upserting. This avoids
partial-payload bugs and API-version field differences, at the cost of one extra
read per webhook.
- **Alternatives considered:** parse the embedded `data.object` — rejected: same
  API-version fragility that already bit the scaffold's id extraction.

### Decision: sync runs before event dispatch, inside the request
Order is verify → dedupe → **sync** → dispatch → mark-processed. Domain
`@EventListener`s therefore see already-updated local rows. Sync failure returns
`500` so the provider retries; a listener failure does not (still `200`), matching
the existing "broken listener must not cause infinite retries" rule.
- **Alternatives considered:** async sync via a queue — deferred; adds a broker
  dependency. The event log already enables a later async reprocessor.

### Decision: stale-event guard via a per-entity `lastEventAt` column
Providers can deliver out of order. Each synced entity gets a nullable
`lastEventAt` holding the `occurredAt` of the newest processor event already
reflected in the row. Before writing, if the incoming event is older, drop it
(`SKIPPED_STALE`); on a write, advance `lastEventAt`. Coarser than per-field
versioning but sufficient and simple, and it lives on the entity so a single
`UPDATE` carries it.

### Decision: `NoOpStateSynchronizer` default
`pay-autoconfigure` always wires a `PayStateSynchronizer`; if the active
processor ships no implementation, it is the no-op (dispatch-only, today's
behaviour). Keeps the wiring unconditional.

### Decision: `customer.deleted` never deletes billing history
Map it to clearing the processor link / flagging, not a cascade delete —
`pay_charges` / `pay_invoices` are `ON DELETE RESTRICT` for exactly this reason.

## Risks / Trade-offs
- Extra Stripe read per webhook (rate-limit pressure under burst redelivery);
  mitigated by the dedupe check happening first.
- Sync + dispatch in one request lengthens webhook processing time; the
  `pay.webhooks.processing.duration` timer will show it — acceptable for v1.

## Migration Plan
Adds `synced_at` to `pay_webhook_event_log` and a nullable `last_event_at` to
`pay_subscriptions` / `pay_charges` / `pay_invoices` / `pay_payment_methods` /
`pay_customers` / `pay_prices` (no backfill needed — a null marker means "accept
the next event"). Lands after `add-payments-stripe` and
`add-payments-autoconfigure`.

## Open Questions
- Whether to expose a manual `POST /pay/admin/webhooks/{id}/resync` — yes, but it
  belongs to `add-admin-ui` (webhook retry action), not here.
