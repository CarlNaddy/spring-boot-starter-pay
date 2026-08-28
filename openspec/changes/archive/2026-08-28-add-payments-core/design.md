## Context
`pay-core` must stay free of any Spring Boot dependency (SPEC §2.1) while still
providing JPA entities and Spring Data repository interfaces. It is consumed by
`pay-stripe` (adapter), `pay-autoconfigure` (bean wiring), and directly by host
application code, which must never see a `com.stripe.*` type.

## Goals / Non-Goals
- **Goals:** a stable `PaymentProcessor` SPI covering the full SPEC §4 method
  table; entities with the complete SPEC §2.1 column set; a webhook idempotency
  primitive; a normalized event vocabulary; a processor-agnostic exception tree.
- **Non-Goals:** any Stripe specifics (that is `add-payments-stripe`); HTTP
  concerns; autoconfiguration; multi-currency conversion.

## Decisions

### Decision: `Money` stored as minor units + currency code, mapped by converter
Persist as two columns (`*_cents BIGINT NOT NULL`, `*_currency VARCHAR(3) NOT
NULL`) via a JPA `AttributeConverter` / `@Embeddable`. Keeps arithmetic exact
(no floating point), matches Stripe's integer-cents model, and is index/query
friendly.
- **Alternatives considered:** `BigDecimal` amount column — rejected: invites
  rounding drift and scale mismatches with Stripe. Joda-Money / javax-money
  (JSR-354) — rejected: extra dependency for a value type we can own in ~120 LOC.

### Decision: metadata as `jsonb` via `@JdbcTypeCode(SqlTypes.JSON)`
Hibernate 6.2+ maps `Map<String,String>` to Postgres `jsonb` natively.
`hibernate-core` is a `compileOnly` dependency (the annotation is on the
classpath at build time; the host app already has Hibernate at runtime).
- **Trade-off:** ties the JSON mapping to Hibernate specifically. Acceptable —
  the whole persistence layer already assumes Hibernate as the JPA provider.

### Decision: idempotency guard leans on the DB unique constraint
`markReceived` inserts a `PayWebhookEventLog` row; the unique index on
`(processor, processorEventId)` is the real guard. A caught
`DataIntegrityViolationException` means "another delivery already won" — return
`alreadyProcessed = true` rather than pre-checking with a `SELECT` (which races).
- **Alternatives considered:** in-memory `Set` / Caffeine cache — rejected: does
  not survive restarts or multiple instances, and Stripe redeliveries can arrive
  days later.

### Decision: mutating SPI calls take an explicit idempotency key
`charge`, `refund`, `subscribe`, `createCustomer` accept a caller-supplied
deterministic key (e.g. `"charge:" + ownerId + ":" + clientRequestId`). The
adapter forwards it as the processor's idempotency header. This is the only way
to stop a double-clicked "Pay" button from double-charging (SPEC §4.1).
- **Alternatives considered:** auto-generate a key inside the adapter — rejected:
  a retried application call would generate a *new* key and still double-charge.

### Decision: entity equality by id only
`equals`/`hashCode` use the generated UUID, null-safe for un-persisted
instances. Avoids the well-known JPA pitfall of business-key equality changing
after flush.

### Decision: `PayEventDispatcher` stays in `pay-core`
It depends only on repositories + `ApplicationEventPublisher` (from
`spring-context`, which `pay-core` already allows). Keeping it here lets the
adapter and autoconfigure modules share one normalization path.

## Risks / Trade-offs
- `compileOnly` Hibernate means `pay-core` unit tests that touch the JSON mapping
  need Hibernate on the test classpath — add it as `testImplementation`.
- Extending `PaymentProcessor` now, before the Stripe adapter exists, risks SPI
  churn. Mitigated by deriving every method directly from SPEC §4's fixed table.

## Migration Plan
Landed as one change; `pay-stripe` and `pay-autoconfigure` are broken by it and
are rebuilt in their own subsequent changes (they do not compile against the old
SPI anyway once this merges — sequence the branches accordingly).

## Open Questions
- Whether `quantity` on `PaySubscription` should be `int` or `long` — Stripe
  allows large quantities for metered-style seats; default to `long`, revisit if
  the SPI ergonomics suffer.
