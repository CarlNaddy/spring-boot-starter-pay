## Why
Pay ships `Pay::FakeProcessor` so applications can test their billing flows —
subscribe, charge, trial, cancel, webhook handling — with no network and no
Stripe account. Our library's own tests use WireMock, but downstream apps need a
first-class fake they can turn on with one property.

## What Changes
- **`FakePaymentProcessor`** in `pay-core` (`name() == "fake"`), implementing the
  full `PaymentProcessor` SPI purely against the `pay-core` repositories:
  - `createCustomer` / `findOrCreateCustomer` → persist a `PayCustomer` with a
    generated `fake_cus_...` id.
  - `charge` → persist a `PayCharge`; status is `SUCCEEDED` unless the amount
    matches a configured "decline" trigger (`FakePaymentProcessor.DECLINE_AMOUNT`)
    → `PayCardDeclinedException`; a "requires action" trigger → `REQUIRES_ACTION`
    with a fake `clientSecret`.
  - `subscribe` → persist a `PaySubscription` (`TRIALING` if `trialPeriodDays`
    set, else `ACTIVE`); `swapPlan` / `cancelSubscription` / `resume` / `pause` /
    `changeQuantity` mutate and persist.
  - `createSetupIntent` / `retrievePaymentMethod` / `syncPrice` /
    `listInvoices` → deterministic in-memory/persisted fakes.
  - `createCheckoutSession` / `createBillingPortalSession` → stub URLs
    (added by `add-stripe-checkout-and-portal`).
  - `parseWebhook` → accepts a simple JSON envelope the app/tests POST directly
    (no signature), producing a `PayWebhookEvent`; a companion
    `FakeWebhooks.emit(type, entity)` helper builds and posts them.
- **Autoconfiguration**: register the `FakePaymentProcessor` bean when
  `pay.default-processor=fake` **or** when it is the only processor on the
  classpath (no `stripe-java`). It joins the `PaymentProcessorRegistry` like any
  other processor.
- **State sync**: a `FakeStateSynchronizer` (or the no-op) so the webhook flow is
  identical in shape to production.
- Test-support artifacts (`FakeWebhooks`, trigger constants) are on the main
  classpath (like Pay's), documented as test/dev use.

## Impact
- Affected specs: `fake-processor` (new)
- Affected code: `pay-core` new `dev.payspring.core.processor.fake.*`,
  `pay-autoconfigure` `PayFakeProcessorAutoConfiguration`
- Depends on `add-payments-core`, `add-payment-processor-registry`.
