## 1. FakePaymentProcessor
- [ ] 1.1 `dev.payspring.core.processor.fake.FakePaymentProcessor implements PaymentProcessor`, ctor takes the `pay-core` repositories + a `FakeIds` generator (deterministic per-instance counter, seeded by prompt/index — no `Math.random`)
- [ ] 1.2 `name()` → `"fake"`
- [ ] 1.3 `createCustomer`/`findOrCreateCustomer` → persist `PayCustomer` (`processorId = "fake_cus_" + n`)
- [ ] 1.4 `charge` → persist `PayCharge`; `DECLINE_AMOUNT` (constant) → `PayCardDeclinedException("card_declined")`; `ACTION_REQUIRED_AMOUNT` → status `REQUIRES_ACTION` + `clientSecret = "fake_secret_" + n`; otherwise `SUCCEEDED`
- [ ] 1.5 `refund` → `applyRefund` + persist; status `REFUNDED`/`PARTIALLY_REFUNDED`
- [ ] 1.6 `subscribe` → persist `PaySubscription` (`TRIALING` + `trialEndsAt` when `trialPeriodDays` set, else `ACTIVE`; `currentPeriodEnd = now + 30d`)
- [ ] 1.7 `swapPlan` / `cancelSubscription(atPeriodEnd)` / `resume` / `pause` / `unpause` / `changeQuantity` → mutate + persist, matching the real status semantics
- [ ] 1.8 `createSetupIntent` → `SetupIntentResult("fake_seti_secret_" + n, "fake_seti_" + n)`
- [ ] 1.9 `retrievePaymentMethod` → persisted `PayPaymentMethod` (`brand="visa"`, `last4="4242"`)
- [ ] 1.10 `syncPrice` → upsert a `PayPrice` (`unitAmount = Money.of(1000,"USD")`, `interval = MONTH`, `productId = "fake_prod"`, or from a registered fake price table) and return it
- [ ] 1.11 `listInvoices` → persisted `PayInvoice` rows for the customer
- [ ] 1.12 `parseWebhook(rawBody, sig)` → parse a `{ "type": "...", "id": "...", "data": {...} }` envelope into a `PayWebhookEvent`; ignore the signature

## 2. Test-support helpers (main classpath)
- [ ] 2.1 `FakePaymentProcessor.DECLINE_AMOUNT`, `ACTION_REQUIRED_AMOUNT` public constants
- [ ] 2.2 `FakeWebhooks` helper: `String envelope(PayWebhookEvent.Type type, String processorId)` and a convenience to POST it to `/pay/webhooks/fake` in tests
- [ ] 2.3 Javadoc: "for local development and tests; do not enable in production"

## 3. Autoconfiguration
- [ ] 3.1 `PayFakeProcessorAutoConfiguration` in `pay-autoconfigure`: register `FakePaymentProcessor` when `pay.default-processor=fake` OR `@ConditionalOnMissingClass("com.stripe.model.Event")`
- [ ] 3.2 `@ConditionalOnMissingBean(name = "fakePaymentProcessor")`
- [ ] 3.3 Contributes to `PaymentProcessorRegistry` like any processor
- [ ] 3.4 `FakeStateSynchronizer` (or fall back to `NoOpStateSynchronizer`)
- [ ] 3.5 Order it after `PayStripeAutoConfiguration` so Stripe wins when both are present unless `pay.default-processor=fake`

## 4. Tests
- [ ] 4.1 With only `pay-autoconfigure` (no `pay-stripe`), the sole `PaymentProcessor` is `FakePaymentProcessor`
- [ ] 4.2 Full offline flow: `findOrCreateCustomer` → `subscribe(trial)` → `swapPlan` → `cancelSubscription(true)` → all rows persisted with expected statuses
- [ ] 4.3 `charge(DECLINE_AMOUNT)` → `PayCardDeclinedException`; `charge(ACTION_REQUIRED_AMOUNT)` → `REQUIRES_ACTION` + `clientSecret`
- [ ] 4.4 `FakeWebhooks` POST of a `SUBSCRIPTION_CANCELED` envelope → dispatcher publishes `PaySubscriptionEvent`; idempotency `409` on replay
- [ ] 4.5 `pay.default-processor=fake` with `pay-stripe` also present → registry default is `fake`

## 5. Verify
- [ ] 5.1 `./gradlew :pay-core:build :pay-autoconfigure:build` green; `pay-core` coverage ≥80%
- [ ] 5.2 `openspec validate --strict` passes
