## Context
`pay-stripe` is the SDK boundary. Everything Stripe-shaped stops here; callers see
only `pay-core` types. Tests must run in CI both with a real Stripe test-mode key
and, for fork/secret-less PRs, against recorded fixtures.

## Goals / Non-Goals
- **Goals:** complete SPI implementation with real SDK calls, write idempotency,
  full webhook catalog mapping, exhaustive error translation, deterministic tests.
- **Non-Goals:** persistence of subscriptions/invoices/payment-methods (the
  autoconfigure/dispatcher layer and host app own that); HTTP endpoint; retry
  scheduling.

## Decisions

### Decision: robust webhook object-id extraction with raw-JSON fallback
`Event.getDataObjectDeserializer().getObject()` returns empty when the event was
produced by a newer Stripe API version than the pinned SDK. The mapper first
tries the typed deserializer, then falls back to parsing
`event.getData().getObject()` JSON for `id` (and for `charge`/`invoice` events
also the `payment_intent` / `subscription` reference the dispatcher needs).
- **Alternatives considered:** pin the account's API version and only use the
  typed path — rejected: the library can't control the consumer's Stripe account
  settings.

### Decision: idempotency key is caller-supplied, forwarded via RequestOptions
Per SPEC §4.1, the adapter never invents the key. It threads the caller's key
into `RequestOptions.builder().setIdempotencyKey(...)` for `create`/`charge`/
`refund`/`subscribe`. Read calls carry no key.
- **Trade-off:** callers must construct deterministic keys; documented on the SPI
  and in the module README.

### Decision: separate `Verifier`, `Mapper`, `ErrorTranslator`, `IdMapper` classes
The scaffold folds all of this into `StripeProcessor`. Splitting them keeps each
unit-testable in isolation (the mapper against fixtures, the translator against
synthetic exceptions) and matches SPEC §2.2's named class list.

### Decision: SCA handled by returning `REQUIRES_ACTION` + `clientSecret`
`charge()` does not attempt server-side 3-D Secure. When the PaymentIntent needs
authentication it returns a `PayCharge` with status `REQUIRES_ACTION` and the
transient `clientSecret`, so the frontend runs `stripe.confirmCardPayment()`
(SPEC §4.2). Custom SCA UI is out of scope.

### Decision: `StripeClient` instance, not global `Stripe.*` statics
`stripe-java` is pinned at **33.x** and used through an injected `StripeClient`
(`stripeClient.customers().create(...)`), built once from the API key +
connect/read timeouts with the API version pinned. The scaffold's
`com.stripe.Stripe.apiKey` static assignment is removed entirely. This keeps SDK
state per-processor (clean multi-account / test isolation) and removes a
process-global mutation. `com.stripe.net.Webhook.constructEvent` remains a static
utility and is fine to call directly.
- **Alternatives considered:** keep 27.2.0 + static config as the SPEC shows —
  rejected: 27.2.0 is ~1 year old and the static style is the exact fragility we
  want gone.

## Risks / Trade-offs
- `stripe-java` 33.x API surface differs from the scaffold (which was written for
  27.x static calls) — resource accessors, param builders, and some getters moved.
  Implementers verify against the pinned 33.x Javadoc, not memory or the scaffold.
- Fixture drift: recorded WireMock responses can lag real Stripe. Mitigated by
  the nightly live smoke test gated on `STRIPE_TEST_API_KEY`.

## Migration Plan
Replaces the scaffold `StripeProcessor` and `StripeOperationException` wholesale.
Lands after `add-payments-core`.

## Open Questions
- None. SDK version (33.x) and API style (`StripeClient` instance) are decided.
