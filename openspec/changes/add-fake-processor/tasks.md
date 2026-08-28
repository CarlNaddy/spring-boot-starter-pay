## 1. FakePaymentProcessor
- [x] 1.1 `dev.payspring.core.processor.fake.FakePaymentProcessor implements PaymentProcessor`, ctor takes the `pay-core` repositories + a `FakeIds` generator (deterministic per-instance counter, seeded by prompt/index — no `Math.random`)
- [x] 1.2 `name()` → `"fake"`
- [x] 1.3 `createCustomer`/`findOrCreateCustomer` → persist `PayCustomer` (`processorId = "fake_cus_" + n`)
- [x] 1.4 `charge` → persist `PayCharge`; `DECLINE_AMOUNT` (constant) → `PayCardDeclinedException("card_declined")`; `ACTION_REQUIRED_AMOUNT` → status `REQUIRES_ACTION` + `clientSecret = "fake_secret_" + n`; otherwise `SUCCEEDED`
- [x] 1.5 `refund` → `applyRefund` + persist; status `REFUNDED`/`PARTIALLY_REFUNDED`
- [x] 1.6 `subscribe` → persist `PaySubscription` (`TRIALING` + `trialEndsAt` when `trialPeriodDays` set, else `ACTIVE`; `currentPeriodEnd = now + 30d`)
- [x] 1.7 `swapPlan` / `cancelSubscription(atPeriodEnd)` / `resume` / `pause` / `unpause` / `changeQuantity` → mutate + persist, matching the real status semantics
- [x] 1.8 `createSetupIntent` → `SetupIntentResult("fake_seti_secret_" + n, "fake_seti_" + n)`
- [x] 1.9 `retrievePaymentMethod` → persisted `PayPaymentMethod` (`brand="visa"`, `last4="4242"`)
- [x] 1.10 `syncPrice` → upsert a `PayPrice` (`unitAmount = Money.of(1000,"USD")`, `interval = MONTH`, `productId = "fake_prod"`, or from a registered fake price table) and return it
- [x] 1.11 `listInvoices` → persisted `PayInvoice` rows for the customer
- [x] 1.12 `parseWebhook(rawBody, sig)` → parse a `{ "type": "...", "id": "...", "data": {...} }` envelope into a `PayWebhookEvent`; ignore the signature

## 2. Test-support helpers (main classpath)
- [x] 2.1 `FakePaymentProcessor.DECLINE_AMOUNT`, `ACTION_REQUIRED_AMOUNT` public constants
- [x] 2.2 `FakeWebhooks` helper: `String envelope(PayWebhookEvent.Type type, String processorId)` and a convenience to POST it to `/pay/webhooks/fake` in tests
- [x] 2.3 Javadoc: "for local development and tests; do not enable in production"

## 3. Autoconfiguration
- [x] 3.1 `PayFakeProcessorAutoConfiguration` in `pay-autoconfigure`: register `FakePaymentProcessor` when `pay.default-processor=fake` OR `@ConditionalOnMissingClass("com.stripe.model.Event")`
- [x] 3.2 `@ConditionalOnMissingBean(name = "fakePaymentProcessor")`
- [x] 3.3 Contributes to `PaymentProcessorRegistry` like any processor
- [x] 3.4 `FakeStateSynchronizer` (or fall back to `NoOpStateSynchronizer`)
- [x] 3.5 Order it after `PayStripeAutoConfiguration` so Stripe wins when both are present unless `pay.default-processor=fake`

## 4. Tests
- [x] 4.1 With only `pay-autoconfigure` (no `pay-stripe`), the sole `PaymentProcessor` is `FakePaymentProcessor`
- [x] 4.2 Full offline flow: `findOrCreateCustomer` → `subscribe(trial)` → `swapPlan` → `cancelSubscription(true)` → all rows persisted with expected statuses
- [x] 4.3 `charge(DECLINE_AMOUNT)` → `PayCardDeclinedException`; `charge(ACTION_REQUIRED_AMOUNT)` → `REQUIRES_ACTION` + `clientSecret`
- [x] 4.4 `FakeWebhooks` POST of a `SUBSCRIPTION_CANCELED` envelope → dispatcher publishes `PaySubscriptionEvent`; idempotency `409` on replay
- [x] 4.5 `pay.default-processor=fake` with `pay-stripe` also present → registry default is `fake`

## 5. Verify
- [x] 5.1 `./gradlew :pay-core:build :pay-autoconfigure:build` green; `pay-core` coverage ≥80%

- [x] 5.2 `openspec validate --strict` passes

## Note — completed after add-payments-autoconfigure + add-webhook-state-sync

Sections 1-2 shipped with the original commit. Section 3 landed once
`pay-autoconfigure` compiled again: `PayFakeProcessorAutoConfiguration`
registers `FakePaymentProcessor` when `pay.default-processor=fake` OR the Stripe
SDK is absent (an OR that needs a custom `Condition`), `@ConditionalOnMissingBean`
so a host bean wins, ordered after `PayStripeAutoConfiguration`; the webhook flow
falls through to `NoOpStateSynchronizer` (3.4). Tests:
`PayFakeProcessorAutoConfigurationTest` (property-selected; backs off when Stripe is
present and unrequested; host-bean-wins; and 4.1 proper — a `FilteredClassLoader`
that hides `com.stripe.model.Event` proves the fake is the sole processor when the
Stripe SDK is absent). 4.4 (FakeWebhooks POST -> PaySubscriptionEvent + 409 replay)
and the registry-default check run in `PaymentsIntegrationTest` against a real
in-process PostgreSQL (no Docker).
