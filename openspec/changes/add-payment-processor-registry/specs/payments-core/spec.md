## ADDED Requirements

### Requirement: Payment processor registry
The system SHALL provide `PaymentProcessorRegistry` with `get(name)`,
`find(name)`, `getDefault()`, and `all()`, keyed case-insensitively on
`PaymentProcessor.name()`. `DefaultPaymentProcessorRegistry` SHALL reject
construction when two processors share a name.

#### Scenario: Single processor needs no default
- **WHEN** exactly one `PaymentProcessor` is registered and no default is configured
- **THEN** `getDefault()` returns that processor

#### Scenario: Ambiguous default
- **WHEN** two processors are registered and no default is configured
- **THEN** `getDefault()` throws, and the message lists both names and points to `pay.default-processor`

#### Scenario: Case-insensitive lookup
- **WHEN** a processor is registered as `stripe` and `find("STRIPE")` is called
- **THEN** it is returned

#### Scenario: Unknown name
- **WHEN** `get("paddle")` is called and no such processor is registered
- **THEN** a `NoSuchPaymentProcessorException` is thrown

### Requirement: Processor selection follows the customer
Operations on an existing `PayCustomer` SHALL use the processor named by
`PayCustomer.processor`. Only the creation of a new customer SHALL fall back to
`PaymentProcessorRegistry.getDefault()`.

#### Scenario: Existing customer on a non-default processor
- **WHEN** a `PayCustomer` has `processor = "fake"` while the default is `stripe`
- **THEN** `registry.forCustomer(customer)` returns the `fake` processor
