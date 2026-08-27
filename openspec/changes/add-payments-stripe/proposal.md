## Why
`pay-stripe` is the one place `com.stripe.*` is allowed. It must implement the
full `PaymentProcessor` SPI against the real `stripe-java` SDK (SPEC §4), map the
full webhook catalog (§4.4), translate every relevant `StripeException` subtype
into a `pay-core` exception, and enforce write idempotency (§4.1). The scaffold
has a partial `StripeProcessor` with a known-fragile webhook id extraction.

## What Changes
- Rebuild `StripeProcessor` against the extended SPI: `createCustomer`,
  `findOrCreateCustomer`, `updateCustomer`, `charge` (PaymentIntent, `confirm`,
  `off_session`, SCA `REQUIRES_ACTION` + `clientSecret`), `refund`, `subscribe`
  (`payment_behavior=default_incomplete`, trial), `cancelSubscription`,
  `swapPlan` (proration), `createSetupIntent`, `retrievePaymentMethod`,
  `syncPrice`, `listInvoices`.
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
  test fixtures under `pay-stripe/src/test/resources/stripe/`,
  `pay-stripe/build.gradle.kts` (WireMock, `stripe-java` via catalog)
- Depends on `add-payments-core` (extended SPI + exception tree).
