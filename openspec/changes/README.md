# Change pipeline

Derived from `spring-boot-starter-pay-SPEC.md` §10 (Delivery Plan) and the
Pay-parity review (`openspec/PAY-PARITY-ASSESSMENT.md`). Each change ends in a
compiling, tested, mergeable state.

## Order & dependencies

| # | Change | SPEC / source | Depends on |
|---|---|---|---|
| 1 | `bootstrap-build-toolchain` | §7 (partial) | — |
| 2 | `add-payments-core` | §10.1 | 1 |
| 3 | `add-payment-processor-registry` | parity #10 | 2 |
| 4 | `add-payments-stripe` | §10.2 | 2, 3 |
| 5 | `add-fake-processor` | parity #9 | 2, 3 |
| 6 | `add-payments-autoconfigure` | §10.3 | 3, 4 |
| 7 | `add-webhook-state-sync` | parity #1 | 4, 6 |
| 8 | `add-stripe-checkout-and-portal` | parity #3, #4 | 4, 6 |
| 9 | `add-billing-notifications` | parity #5 | 2, 6 (adds `pay-mail`) |
| 10 | `add-auth` | §10.4 | 1, 9 (`pay-mail`) |
| 11 | `add-auth-autoconfigure` | §10.5 | 10 (bridge also 2) |
| 12 | `add-admin-ui` | parity #12 | 6, 7 |
| 13 | `add-samples-demo-app` | §10.6 | 4, 6, 7, 8, 11, 12 |
| 14 | `add-ci-and-publishing` | §10.7 | 1, 4 |

**Parallel tracks:** payments (2–8) and auth (10–11) are largely independent and
rejoin at the sample. `add-billing-notifications` (9) introduces the shared
`pay-mail` module, so `add-auth` (10) is re-based onto it rather than defining its
own email abstraction. `add-admin-ui` (12) depends on the sync writer (7) for
its read models to be current.

## Toolchain (decided)
- **Java 21 (LTS)** — SPEC mandate, Spring Boot 3.3.x baseline, LTS, matches
  scaffold language features. Pinned via a Gradle toolchain.
- **Gradle 8.14.3** — newest release validated against the Spring Boot 3.3.4
  Gradle plugin and `io.spring.dependency-management`. Gradle 9 deferred until a
  Spring Boot 3.4+/4.0 bump.

Rationale detail: `bootstrap-build-toolchain/design.md`.

## Resolved decisions
Full list in `openspec/project.md` ("Resolved decisions"). Highlights:
- Webhook → local-state sync is in; the SPI persists every operation.
- Checkout Sessions + Billing Portal are in the SPI.
- Toggleable billing emails via a shared `pay-mail` module.
- `FakePaymentProcessor` ships in `pay-core`.
- `PaymentProcessorRegistry` designed now; Stripe + Fake implementations ship.
- Admin UI is in: server-rendered Thymeleaf, `pay-admin` module, authority-
  guarded, refund / subscription / webhook-retry actions, audit-logged.
- OAuth2 = login only (no authorization server); Google via OIDC, GitHub via OAuth2.

### Pre-implementation review (2026-08)
- **Spring Boot 3.3.4** kept as-is per the SPEC (EOL; bump is the first post-1.0 item).
- **Java 21 LTS**, **Gradle 8.14.3** unchanged.
- **stripe-java 33.x** via an injected `StripeClient` (not the SPEC's static API).
- **Apache-2.0**, repo `github.com/CarlNaddy/spring-boot-starter-pay`, author Carl Naddy.
- New **`PayPrice`** entity (cache for `syncPrice`; backs price display + admin MRR).
- `pay-mail`'s Spring Boot dep is `compileOnly` so `pay-auth` stays autoconfigure-free.
- Both **OIDC** (`PayOidcUserService`) and **OAuth2** (`PayOAuth2UserService`) user services.
- Per-entity **`lastEventAt`** column backs the webhook stale-event guard.
- Entity ids are **UUIDv7** (`@UuidGenerator(style = TIME)`).
- Remember-me is **hash-based** (no persistent-token table).

## New modules introduced
- `pay-mail` (change 9) — email abstraction + impls + templates
- `pay-admin`, `pay-admin-autoconfigure` (change 12) — admin UI

`bootstrap-build-toolchain` is updated to register these in `settings.gradle.kts`
and the publish/coverage conventions.

## Validation
Run `openspec validate --strict` for each change before review. Archive with
`openspec archive <change-id>` once merged and deployed.
