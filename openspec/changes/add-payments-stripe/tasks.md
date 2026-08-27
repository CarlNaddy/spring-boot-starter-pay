## 1. Client & configuration
- [ ] 1.1 `StripeProcessor` takes a built `StripeClient`, `webhookSecret`, and the `pay-core` repositories (customer, charge, subscription, payment-method, invoice, price)
- [ ] 1.2 A `StripeClientFactory` builds the `StripeClient` from `apiKey` + connect/read timeouts (`StripeClient.builder().setApiKey(...).setConnectTimeout(...).setReadTimeout(...)`); pin the Stripe API version explicitly
- [ ] 1.3 Per-call idempotency via `RequestOptions.builder().setIdempotencyKey(...)` passed to the client method; read calls pass none
- [ ] 1.4 Reject a null/blank `apiKey` when building the client with `IllegalStateException` (fail fast; also enforced by autoconfigure)
- [ ] 1.5 All SDK calls go through the instance client (`stripeClient.customers()`, `.paymentIntents()`, `.subscriptions()`, `.refunds()`, `.prices()`, `.invoices()`, `.setupIntents()`, `.checkout().sessions()`, `.billingPortal().sessions()`); no `com.stripe.Stripe.*` static mutation anywhere

## 2. StripeIdMapper
- [ ] 2.1 `encode(ownerType, ownerId) -> Map<String,String>` producing `{ownerType, ownerId}` metadata
- [ ] 2.2 `ownerRef(Customer) -> OwnerRef(ownerType, ownerId)` reading it back, tolerant of missing keys
- [ ] 2.3 Used by `createCustomer`, `updateCustomer`, and webhook customer mapping

## 3. Customer operations
- [ ] 3.1 `createCustomer` → `Customer.create` with `email`, `name`, metadata from `StripeIdMapper`, idempotency key; persist `PayCustomer`
- [ ] 3.2 `findOrCreateCustomer` → repo lookup by `(ownerType, ownerId, "stripe")`, else `createCustomer`
- [ ] 3.3 `updateCustomer` → `Customer.update` for email/name/metadata drift; persist

## 4. Charge & refund
- [ ] 4.1 `charge` → `PaymentIntent.create` with `customer`, `amount`, `currency`, optional `payment_method`, `confirm=true`, `off_session` when requested, idempotency key
- [ ] 4.2 Map PI status: `succeeded`→`SUCCEEDED`; `requires_action`/`requires_confirmation`→`REQUIRES_ACTION` (populate transient `clientSecret`); `requires_payment_method`/`canceled`→`FAILED` (populate `failureCode`/`failureMessage` from `last_payment_error`); else `PENDING`-equivalent handling per SPI
- [ ] 4.3 Persist the `PayCharge` via `StripeSyncMapper` (card brand/last4/exp snapshot, metadata) and return the managed row
- [ ] 4.4 `refund` → `Refund.create` (full or partial `amount`), idempotency key; `PayCharge.applyRefund` then save
- [ ] 4.5 Wrap every `StripeException` through `StripeErrorTranslator`

## 5. Subscription operations
- [ ] 5.1 `subscribe` → `Subscription.create` with `items=[{price}]`, `payment_behavior=default_incomplete`, `trial_period_days` when set, `default_payment_method` when set, idempotency key
- [ ] 5.2 Populate + **persist** `PaySubscription` (period start/end, trial end, quantity, status via `mapStatus`) through `StripeSyncMapper`
- [ ] 5.3 `cancelSubscription` → `Subscription.update(cancel_at_period_end=true)` when `atPeriodEnd`, else `Subscription.cancel()`; upsert local row
- [ ] 5.4 `swapPlan` → `Subscription.update` replacing item price with `proration_behavior=create_prorations`; upsert
- [ ] 5.5 `resume` → `Subscription.update(cancel_at_period_end=false)` (grace-period un-cancel); reject if already ended
- [ ] 5.6 `pause` → `Subscription.update(pause_collection=...)`; `unpause` clears it; map to/from `PAUSED`
- [ ] 5.7 `changeQuantity` → `Subscription.update` item `quantity` with `proration_behavior=create_prorations`

## 5a. StripeSyncMapper
- [ ] 5a.1 `upsertSubscription(com.stripe.model.Subscription)` → find-or-create `PaySubscription` by `processorId`, set all mirrored fields, save
- [ ] 5a.2 `upsertCharge(PaymentIntent | Charge)`, `upsertInvoice(Invoice)`, `upsertPaymentMethod(PaymentMethod)`, `upsertPrice(Price)` equivalents
- [ ] 5a.3 Resolve the owning `PayCustomer` from the Stripe `customer` id; if unknown, log and skip (do not throw)
- [ ] 5a.4 On update, set the entity's `lastEventAt` from the source event time so the sync writer's stale-guard has a marker
- [ ] 5a.5 Every mutating SPI method and the webhook sync path call these — no duplicate mapping logic

## 6. Card-on-file & price sync
- [ ] 6.1 `createSetupIntent` → `stripeClient.setupIntents().create(...)`; return `SetupIntentResult(clientSecret, id)`
- [ ] 6.2 `retrievePaymentMethod` → `stripeClient.paymentMethods().retrieve(...)`; upsert `PayPaymentMethod` (type/brand/last4/exp)
- [ ] 6.3 `syncPrice` → `stripeClient.prices().retrieve(...)` (expand `product`); upsert a `PayPrice` (unitAmount as `Money`, interval, intervalCount, productId, nickname, active) via `StripeSyncMapper`; return the managed entity
- [ ] 6.4 `listInvoices` → `stripeClient.invoices().list(...)`; upsert `List<PayInvoice>`

## 7. StripeWebhookVerifier
- [ ] 7.1 Constructor takes `webhookSecret`; reject blank
- [ ] 7.2 `verify(rawBody, signatureHeader) -> com.stripe.model.Event`; on `SignatureVerificationException` throw `PayInvalidWebhookSignatureException`
- [ ] 7.3 Never re-serialize the body before verifying

## 8. StripeEventMapper
- [ ] 8.1 Map every §4.4 type to a `PayWebhookEvent.Type` + the needed id(s) in `rawData`
- [ ] 8.2 Object-id extraction: try `getDataObjectDeserializer().getObject()`; on failure parse `event.getData().getObject()` raw JSON for `id` (and `payment_intent` / `subscription` refs where the top object is a `charge` or `invoice`)
- [ ] 8.3 `parseWebhook` = verifier + mapper; returns a fully populated `PayWebhookEvent` (`processor`, `processorEventId`, `type`, `occurredAt`, `rawData`)
- [ ] 8.4 Unknown Stripe types → `Type.UNKNOWN`, logged at debug

## 9. StripeErrorTranslator
- [ ] 9.1 `CardException` → `PayCardDeclinedException` (decline code + message)
- [ ] 9.2 `RateLimitException`, `ApiConnectionException`, `InvalidRequestException`, `AuthenticationException`, `ApiException` → `PayProcessorException("stripe", code, message, cause)`
- [ ] 9.3 Central `translate(StripeException)` used by every catch block in `StripeProcessor`

## 10. Tests
- [ ] 10.1 WireMock fixtures under `src/test/resources/stripe/` for: customer create, PI create (succeeded / requires_action / declined), refund, subscription create / update / cancel, price retrieve, invoice list
- [ ] 10.2 Lifecycle test: customer → charge → refund (full + partial) asserting status transitions
- [ ] 10.3 Lifecycle test: subscribe → swapPlan → cancel (both modes)
- [ ] 10.4 Webhook tests: valid signature parses; tampered body → `PayInvalidWebhookSignatureException`; each §4.4 type maps to the expected `Type`
- [ ] 10.5 Idempotency test: same key on repeated `charge` does not create a second PI (fixture asserts single POST or returns same id)
- [ ] 10.6 `@EnabledIfEnvironmentVariable(STRIPE_TEST_API_KEY)` live smoke test, skipped without the secret (not `@Disabled`)
- [ ] 10.7 ≥80% line coverage for `pay-stripe`

## 11. Build & verify
- [ ] 11.1 `pay-stripe/build.gradle.kts`: `api("com.stripe:stripe-java")` via `libs.stripe.java` (33.x) + `wiremock` from the catalog; `api(project(":pay-core"))`
- [ ] 11.2 No reference to `com.stripe.Stripe.apiKey` or other static SDK config anywhere in the module
- [ ] 11.3 `./gradlew :pay-stripe:build` green with and without `STRIPE_TEST_API_KEY`
- [ ] 11.4 `openspec validate --strict` passes
