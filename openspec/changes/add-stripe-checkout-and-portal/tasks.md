## 1. SPI types (`pay-core`)
- [x] 1.1 `CheckoutMode` enum: `PAYMENT`, `SUBSCRIPTION`, `SETUP`
- [x] 1.2 `CheckoutLineItem(String priceId, long quantity)`
- [x] 1.3 `CheckoutParams` record: `mode`, `List<CheckoutLineItem> lineItems`, `successUrl` (nullable → property default), `cancelUrl` (nullable), `Integer trialPeriodDays`, `boolean allowPromotionCodes`, `String clientReferenceId`, `Map<String,String> metadata` — Bean Validation: non-empty `lineItems` unless `mode==SETUP`
- [x] 1.4 `CheckoutSession(String id, String url, CheckoutMode mode, String paymentStatus)`
- [x] 1.5 `BillingPortalSession(String id, String url)`
- [x] 1.6 Add `createCheckoutSession` + `createBillingPortalSession` to `PaymentProcessor` (Javadoc: hosted flows, URL is provider-hosted, no card data touches the app)

## 2. Stripe implementation
- [x] 2.1 `createCheckoutSession` → `checkout.Session.create` with `customer`, `mode`, `line_items`, `success_url`/`cancel_url` (params or property fallback), `subscription_data.trial_period_days` when set, `allow_promotion_codes`, `client_reference_id`, `metadata` (+ owner metadata); idempotency key `"checkout:" + customerId + ":" + clientReferenceId`
- [x] 2.2 `createBillingPortalSession` → `billingportal.Session.create(customer, return_url)`
- [x] 2.3 Map `StripeException` via `StripeErrorTranslator`
- [x] 2.4 `StripeEventMapper`: add `checkout.session.completed` → `CHECKOUT_COMPLETED` (rawData carries `checkoutSessionId`, `subscriptionId`/`paymentIntentId`, `customerId`); `checkout.session.async_payment_succeeded/failed` → charge types
- [x] 2.5 `StripeStateSynchronizer`: on `CHECKOUT_COMPLETED`, retrieve the session, then upsert the created `PaySubscription` or `PayCharge` and the `PayPaymentMethod`, all linked to the local `PayCustomer`

## 3. Fake processor
- [x] 3.1 `createCheckoutSession` returns `new CheckoutSession(randomFakeId(index), "/pay/fake/checkout/{id}", mode, "unpaid")`
- [x] 3.2 `createBillingPortalSession` returns `new BillingPortalSession(randomFakeId(index), "/pay/fake/portal/{id}")`
- [x] 3.3 A test-only controller in the demo/sample renders those stub pages and can POST "complete" to simulate `checkout.session.completed`

## 4. Config
- [x] 4.1 `PayProperties.Checkout`: `defaultSuccessUrl`, `defaultCancelUrl`, `defaultPortalReturnUrl`
- [x] 4.2 `createCheckoutSession` uses params first, then these, then fails fast if neither is set

## 5. Tests
- [x] 5.1 WireMock fixtures: checkout session create (payment / subscription / setup), portal session create, `checkout.session.completed` webhook
- [x] 5.2 `SUBSCRIPTION` checkout → completed webhook → local `PaySubscription` exists and is linked to the customer
- [x] 5.3 `SETUP` checkout → completed → local `PayPaymentMethod` stored and set default
- [x] 5.4 Portal session returns a URL; `returnUrl` falls back to the property
- [x] 5.5 Fake processor: full offline subscribe-via-checkout flow in a test
- [x] 5.6 Missing success/cancel URL and no default → fail fast

## 6. Demo app
- [x] 6.1 "Subscribe with Checkout" button → `createCheckoutSession(SUBSCRIPTION)` → redirect to `session.url()`
- [x] 6.2 "Manage billing" link → `createBillingPortalSession` → redirect
- [x] 6.3 Success/cancel landing routes

## 7. Verify
- [x] 7.1 `./gradlew :pay-core:build :pay-stripe:build :samples:demo-app:build` green
- [x] 7.2 `openspec validate --strict` passes

## Note — where the tests live

Checkout/portal are covered by fast tests: `CheckoutParamsTest` (validation +
`CheckoutUrls` fallback), `FakePaymentProcessorTest` (offline stub sessions),
`StripeCheckoutTest` (WireMock — subscription/setup checkout, owner metadata +
stable idempotency key on the wire, portal return-url fallback, fail-fast on
missing URLs), `StripeEventMapperTest` (the three `checkout.session.*` types),
`StripeStateSynchronizerTest` (`CHECKOUT_COMPLETED` linking a subscription and a
SETUP session's payment method + default). The demo app gains `BillingController`
(checkout button / portal link / landing routes) and, for `pay.default-processor=fake`,
`FakeCheckoutController` rendering the stub pages with a "Complete" button that
fires the webhook at the app's own endpoint.
