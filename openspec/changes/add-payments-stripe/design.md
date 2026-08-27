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

### Decision: timeouts via configurable `RequestOptions`, not global `Stripe.*` mutation
The scaffold sets `com.stripe.Stripe.apiKey` as a static. Prefer instance-scoped
`RequestOptions` (and `StripeClient` where the SDK version supports it) so two
processors / test isolation don't stomp global state.

## Risks / Trade-offs
- `stripe-java` 27.x API surface may differ from the scaffold's assumptions
  (`sub.getCurrentPeriodEnd()` etc.); implementers verify against the pinned
  version's Javadoc, not memory.
- Fixture drift: recorded WireMock responses can lag real Stripe. Mitigated by
  the nightly live smoke test gated on `STRIPE_TEST_API_KEY`.

## Migration Plan
Replaces the scaffold `StripeProcessor` and `StripeOperationException` wholesale.
Lands after `add-payments-core`.

## Open Questions
- Whether to adopt the newer `StripeClient` (instance) API fully or stay on the
  static/`RequestOptions` style for 27.x — implementer's call based on the pinned
  SDK's stability guarantees.
