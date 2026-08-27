## 1. SPI types (`pay-core`)
- [ ] 1.1 `CheckoutMode` enum: `PAYMENT`, `SUBSCRIPTION`, `SETUP`
- [ ] 1.2 `CheckoutLineItem(String priceId, long quantity)`
- [ ] 1.3 `CheckoutParams` record: `mode`, `List<CheckoutLineItem> lineItems`, `successUrl` (nullable → property default), `cancelUrl` (nullable), `Integer trialPeriodDays`, `boolean allowPromotionCodes`, `String clientReferenceId`, `Map<String,String> metadata` — Bean Validation: non-empty `lineItems` unless `mode==SETUP`
- [ ] 1.4 `CheckoutSession(String id, String url, CheckoutMode mode, String paymentStatus)`
- [ ] 1.5 `BillingPortalSession(String id, String url)`
- [ ] 1.6 Add `createCheckoutSession` + `createBillingPortalSession` to `PaymentProcessor` (Javadoc: hosted flows, URL is provider-hosted, no card data touches the app)

## 2. Stripe implementation
- [ ] 2.1 `createCheckoutSession` → `checkout.Session.create` with `customer`, `mode`, `line_items`, `success_url`/`cancel_url` (params or property fallback), `subscription_data.trial_period_days` when set, `allow_promotion_codes`, `client_reference_id`, `metadata` (+ owner metadata); idempotency key `"checkout:" + customerId + ":" + clientReferenceId`
- [ ] 2.2 `createBillingPortalSession` → `billingportal.Session.create(customer, return_url)`
- [ ] 2.3 Map `StripeException` via `StripeErrorTranslator`
- [ ] 2.4 `StripeEventMapper`: add `checkout.session.completed` → `CHECKOUT_COMPLETED` (rawData carries `checkoutSessionId`, `subscriptionId`/`paymentIntentId`, `customerId`); `checkout.session.async_payment_succeeded/failed` → charge types
- [ ] 2.5 `StripeStateSynchronizer`: on `CHECKOUT_COMPLETED`, retrieve the session, then upsert the created `PaySubscription` or `PayCharge` and the `PayPaymentMethod`, all linked to the local `PayCustomer`

## 3. Fake processor
- [ ] 3.1 `createCheckoutSession` returns `new CheckoutSession(randomFakeId(index), "/pay/fake/checkout/{id}", mode, "unpaid")`
- [ ] 3.2 `createBillingPortalSession` returns `new BillingPortalSession(randomFakeId(index), "/pay/fake/portal/{id}")`
- [ ] 3.3 A test-only controller in the demo/sample renders those stub pages and can POST "complete" to simulate `checkout.session.completed`

## 4. Config
- [ ] 4.1 `PayProperties.Checkout`: `defaultSuccessUrl`, `defaultCancelUrl`, `defaultPortalReturnUrl`
- [ ] 4.2 `createCheckoutSession` uses params first, then these, then fails fast if neither is set

## 5. Tests
- [ ] 5.1 WireMock fixtures: checkout session create (payment / subscription / setup), portal session create, `checkout.session.completed` webhook
- [ ] 5.2 `SUBSCRIPTION` checkout → completed webhook → local `PaySubscription` exists and is linked to the customer
- [ ] 5.3 `SETUP` checkout → completed → local `PayPaymentMethod` stored and set default
- [ ] 5.4 Portal session returns a URL; `returnUrl` falls back to the property
- [ ] 5.5 Fake processor: full offline subscribe-via-checkout flow in a test
- [ ] 5.6 Missing success/cancel URL and no default → fail fast

## 6. Demo app
- [ ] 6.1 "Subscribe with Checkout" button → `createCheckoutSession(SUBSCRIPTION)` → redirect to `session.url()`
- [ ] 6.2 "Manage billing" link → `createBillingPortalSession` → redirect
- [ ] 6.3 Success/cancel landing routes

## 7. Verify
- [ ] 7.1 `./gradlew :pay-core:build :pay-stripe:build :samples:demo-app:build` green
- [ ] 7.2 `openspec validate --strict` passes
