## Why
Pay's core value is a **local mirror** of processor state. Today's design only
looks up an existing local row on webhook receipt and republishes an event — it
never creates or updates rows. So a plan change, renewal (period advance),
`past_due` transition, dispute, or dashboard cancellation on Stripe would never
reach the local `PaySubscription` / `PayCharge` / `PayInvoice` /
`PayPaymentMethod`. This change adds the writer.

## What Changes
- **`PayStateSynchronizer`** interface in `pay-core`:
  `void sync(PayWebhookEvent event)` — idempotently upserts the local entity the
  event describes.
- **`StripeStateSynchronizer`** in `pay-stripe` implementing it via the
  `StripeSyncMapper` from `add-payments-stripe` (retrieves the full object from
  Stripe when the webhook payload is thin, then upserts).
- **Webhook flow reorder** in `pay-autoconfigure`: on a verified, non-duplicate
  event → `synchronizer.sync(event)` → `dispatcher.dispatch(event)` (raw + typed
  Spring events) → `guard.markProcessed`. Sync failure is a `500` (provider
  retries); a broken domain listener is still `200`.
- **Handled transitions** (Stripe): subscription created/updated/deleted/
  trial-will-end → upsert `PaySubscription` (status, period, quantity, price,
  `cancelAtPeriodEnd`, `endedAt`); `payment_intent.*` / `charge.refunded` /
  `charge.dispute.created` → upsert `PayCharge`; `invoice.*` → upsert
  `PayInvoice`; `payment_method.attached/detached` + `customer.updated` → upsert
  `PayPaymentMethod` / `PayCustomer`.
- **Ordering guard** — a stale webhook (older `occurredAt` than the row's last
  sync) SHALL NOT overwrite newer state.
- Metrics: `pay.webhooks.synced{type,processor,outcome}`.

## Impact
- Affected specs: `payments-autoconfigure` (webhook flow), `payments-stripe` (synchronizer)
- Affected code: new `dev.payspring.core.sync.PayStateSynchronizer`,
  `pay-stripe` `StripeStateSynchronizer`, `PayWebhookController` dispatch section,
  `PayEventDispatcher` call site, `PayWebhookEventLog` (add `synced_at`)
- Depends on `add-payments-stripe` (mapper) and `add-payments-autoconfigure`
  (webhook controller + idempotency guard).
