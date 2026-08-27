## Why
Stripe Checkout and the Billing Portal are the primary hosted flows Pay exposes
(`payment_processor.checkout(...)`, `payment_processor.billing_portal(...)`). They
are how most apps take a first payment, collect a card under SCA, and let
customers self-manage plans and payment methods without the app building any of
that UI. Neither is in the current SPI.

## What Changes
- **SPI (`pay-core`)** — add:
  - `CheckoutSession createCheckoutSession(PayCustomer customer, CheckoutParams params)`
    where `CheckoutParams` covers `mode` (`PAYMENT` | `SUBSCRIPTION` | `SETUP`),
    `lineItems` (price id + quantity) or `priceId`, `successUrl`, `cancelUrl`,
    `trialPeriodDays`, `allowPromotionCodes`, `clientReferenceId`, `metadata`.
    `CheckoutSession` = `id`, `url`, `mode`, `paymentStatus`.
  - `BillingPortalSession createBillingPortalSession(PayCustomer customer, String returnUrl)`
    → `id`, `url`.
- **Stripe (`pay-stripe`)** — implement both via
  `com.stripe.model.checkout.Session.create` and
  `com.stripe.model.billingportal.Session.create`; idempotency key on checkout
  creation; owner metadata via `StripeIdMapper`.
- **Webhook coverage** — `checkout.session.completed` and
  `checkout.session.async_payment_succeeded/failed` map to
  `PayWebhookEvent.Type` (`CHECKOUT_COMPLETED`, plus reuse of charge/subscription
  types) and drive `StripeStateSynchronizer` to attach the resulting
  subscription / charge / payment method to the local `PayCustomer`.
- **FakeProcessor** — returns a deterministic fake `CheckoutSession` /
  `BillingPortalSession` (URL to a stub page) so downstream tests exercise the
  flow offline.
- **Config** — `pay.checkout.default-success-url` / `default-cancel-url` /
  `default-portal-return-url` as fallbacks.
- Demo app gains a working "Subscribe with Checkout" button and a "Manage
  billing" link.

## Impact
- Affected specs: `payments-core` (SPI), `payments-stripe`
- Affected code: new `CheckoutParams` / `CheckoutSession` /
  `BillingPortalSession` in `pay-core`; `StripeProcessor` + `StripeEventMapper`
  additions; `FakePaymentProcessor` additions; `PayProperties` checkout block
- Depends on `add-payments-stripe`, `add-fake-processor`, `add-webhook-state-sync`.
