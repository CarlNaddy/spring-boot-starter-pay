## Why
Pay is fundamentally multi-processor (Stripe, Braintree, Paddle, Lemon Squeezy,
Fake). v1 ships only Stripe + Fake, but the abstraction must exist now so adding a
processor later is not a breaking change, and so a single app can run more than
one processor (e.g. Stripe in prod, Fake in tests; or two live processors during
a migration). The scaffold assumes exactly one `PaymentProcessor` bean.

## What Changes
- **`PaymentProcessorRegistry`** interface in `pay-core`:
  `get(String name)`, `find(String name)` (Optional), `getDefault()`, `all()`.
- **`DefaultPaymentProcessorRegistry`** in `pay-core` — constructed from a
  `List<PaymentProcessor>` + a default-name string; validates unique `name()`s;
  `getDefault()` returns the sole processor when only one is registered, else the
  one matching the configured default, else throws with an actionable message.
- **SPI unchanged** otherwise — `PaymentProcessor.name()` already exists and is
  the registry key.
- **Per-customer selection** — document that operations for an existing
  `PayCustomer` use the processor named by `PayCustomer.processor`; only
  brand-new customers use `getDefault()`.
- Autoconfiguration wiring (registry bean, `pay.default-processor` property,
  webhook routing by path segment) is applied in `add-payments-autoconfigure`;
  this change delivers the types + contract + unit tests.

## Impact
- Affected specs: `payments-core`
- Affected code: new `dev.payspring.core.processor.PaymentProcessorRegistry` +
  `DefaultPaymentProcessorRegistry`, unit tests
- Depends on `add-payments-core`. Unblocks `add-fake-processor` and the
  multi-processor webhook routing in `add-payments-autoconfigure`.
