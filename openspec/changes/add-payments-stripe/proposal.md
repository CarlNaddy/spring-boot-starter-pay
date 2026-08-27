## Why
`pay-stripe` is the one place `com.stripe.*` is allowed. It must implement the
full `PaymentProcessor` SPI against `stripe-java` **33.x** using an injected
`StripeClient` instance (SPEC §4's method table applies conceptually; the call
style is `stripeClient.customers().create(...)`, not the SPEC's static
`Customer.create(...)`). It maps the full webhook catalog (§4.4), translates
every relevant `StripeException` subtype into a `pay-core` exception, and enforces
write idempotency (§4.1). The scaffold has a partial `StripeProcessor` on the old
static API with a known-fragile webhook id extraction.

## What Changes
- Rebuild `StripeProcessor` against the extended SPI: `createCustomer`,
  `findOrCreateCustomer`, `updateCustomer`, `charge` (PaymentIntent, `confirm`,
  `off_session`, SCA `REQUIRES_ACTION` + `clientSecret`), `refund`, `subscribe`
  (`payment_behavior=default_incomplete`, trial), `cancelSubscription`,
  `swapPlan` (proration), `resume`, `pause` / `unpause`, `changeQuantity`,
  `createSetupIntent`, `retrievePaymentMethod`, `syncPrice`, `listInvoices`.
- **`StripeClient` instance** — `StripeProcessor` holds a `StripeClient` built
  from the API key + connect/read timeouts. No writes to `com.stripe.Stripe.*`
  statics.
- **Persist on every mutating call** — `charge`, `subscribe`, `refund`,
  `cancelSubscription`, `swapPlan`, `resume`, `pause`, `createSetupIntent`,
  `syncPrice` upsert their entity (`PayCharge` / `PaySubscription` /
  `PayPaymentMethod` / `PayInvoice` / `PayPrice`) via the `pay-core` repositories
  and return the managed instance. Requires `pay-stripe` to receive those
  repositories.
- Add `StripeSyncMapper` — turns a Stripe object (`Subscription`, `Charge`/`PI`,
  `Invoice`, `PaymentMethod`) into an upsert of the matching `pay-core` entity.
  Used by both the webhook path (`add-webhook-state-sync`) and the mutating SPI
  methods so there is one mapping.
- Pass a deterministic `Idempotency-Key` via `RequestOptions` on every mutating
  call.
- Extract `StripeWebhookVerifier` — wraps `Webhook.constructEvent`, throws
  `PayInvalidWebhookSignatureException`.
- Add `StripeEventMapper` — the full §4.4 event catalog → `PayWebhookEvent`, with
  robust object-id extraction (typed deserializer with a raw-JSON fallback).
- Add `StripeErrorTranslator` — `CardException` → `PayCardDeclinedException`,
  `InvalidRequestException` / `RateLimitException` / `ApiConnectionException` /
  `AuthenticationException` → `PayProcessorException` with the raw code.
- Add `StripeIdMapper` — single source of truth for encoding/decoding
  `ownerType:ownerId` in Stripe customer metadata.
- Add `StripeClientProperties` plumbing (connect/read timeout) via
  `RequestOptions` / `StripeClient`.
- Integration tests: Stripe test-mode key in CI secret; WireMock fixture replay
  for secret-less PR builds.

## Impact
- Affected specs: `payments-stripe` (new)
- Affected code: all of `pay-stripe/src/main/java/dev/payspring/stripe/**`, new
  `StripeSyncMapper`, test fixtures under `pay-stripe/src/test/resources/stripe/`,
  `pay-stripe/build.gradle.kts` (WireMock, `stripe-java` via catalog)
- Depends on `add-payments-core` and `add-payment-processor-registry`.
- `createCheckoutSession` / `createBillingPortalSession` are added later by
  `add-stripe-checkout-and-portal`; the webhook-driven sync path is
  `add-webhook-state-sync`. This change provides the `StripeSyncMapper` both reuse.
