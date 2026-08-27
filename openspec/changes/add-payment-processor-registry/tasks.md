## 1. Registry interface
- [ ] 1.1 `PaymentProcessorRegistry` in `dev.payspring.core.processor`: `PaymentProcessor get(String name)`, `Optional<PaymentProcessor> find(String name)`, `PaymentProcessor getDefault()`, `Collection<PaymentProcessor> all()`
- [ ] 1.2 Javadoc: name matching is case-insensitive; `get` throws `NoSuchPaymentProcessorException` (new, extends `PayException`)

## 2. Default implementation
- [ ] 2.1 `DefaultPaymentProcessorRegistry(Collection<PaymentProcessor> processors, String defaultName)`
- [ ] 2.2 Constructor validates: at least one processor; no duplicate `name()` (case-insensitive) → `IllegalStateException` with the clashing name
- [ ] 2.3 `getDefault()`: if `defaultName` set and present → that one; else if exactly one processor → it; else → `IllegalStateException` listing available names and telling the user to set `pay.default-processor`
- [ ] 2.4 `find`/`get` case-insensitive lookup; `all()` returns an unmodifiable view

## 3. Selection contract
- [ ] 3.1 Add a `PayCustomer.processor`-aware helper `forCustomer(PayCustomer)` returning `get(customer.getProcessor())`
- [ ] 3.2 Javadoc on the registry + on `PaymentProcessor` stating: existing customers → their stored processor; new customers → `getDefault()`

## 4. Tests
- [ ] 4.1 Single processor → `getDefault()` returns it with no config
- [ ] 4.2 Two processors, no default set → `getDefault()` throws with both names in the message
- [ ] 4.3 Two processors, default set → correct one
- [ ] 4.4 Duplicate names → constructor throws
- [ ] 4.5 `find("STRIPE")` matches a processor named `stripe`
- [ ] 4.6 `get("nope")` → `NoSuchPaymentProcessorException`

## 5. Verify
- [ ] 5.1 `./gradlew :pay-core:build` green; coverage still ≥80%
- [ ] 5.2 `openspec validate --strict` passes
