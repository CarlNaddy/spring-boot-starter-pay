# OpenSpec readiness assessment — Pay-gem parity + OAuth2

**Date:** 2026-08-27
**Reviewer:** Claude (Sonnet 5)
**Scope reviewed:** the eight change folders under `openspec/changes/`, `openspec/project.md`, `openspec/AGENTS.md`
**Question:** do we have enough information in `openspec/` to implement a Spring Boot equivalent of the Rails **Pay** gem, plus OAuth2?

---

## Status: RESOLVED (2026-08-27)

All gaps below were actioned. Decisions are recorded in
`openspec/project.md` → "Resolved decisions"; the pipeline is in
`openspec/changes/README.md`. Summary of what changed:

| Gap | Resolution | Change(s) |
|---|---|---|
| #1 Webhook → local sync | Added `PayStateSynchronizer` + `StripeStateSynchronizer`; webhook flow reordered to sync-before-dispatch | `add-webhook-state-sync` |
| #2 Persistence ownership | SPI now persists every mutating call; contract test enforces it | `add-payments-core` (edited), `add-payments-stripe` (edited) |
| #3 Checkout Sessions | `createCheckoutSession(mode)` on the SPI + Stripe + Fake | `add-stripe-checkout-and-portal` |
| #4 Billing Portal | `createBillingPortalSession` on the SPI + Stripe + Fake | `add-stripe-checkout-and-portal` |
| #5 Billing emails | New `pay-mail` module + event-driven receipt/refund/action-required/trial/renewal, individually toggleable | `add-billing-notifications` |
| #6 Fake processor | `FakePaymentProcessor` in `pay-core`, autoconfigured | `add-fake-processor` |
| #7 Generic trials | `subscribe` with `trialPeriodDays` → local `TRIALING` row; Fake supports it fully | `add-payments-core` / `add-fake-processor` |
| #8 Subscription ops | `resume`, `pause`/`unpause`, `changeQuantity`, `onGracePeriod()` added | `add-payments-core` (edited) |
| #9 Multi-processor | `PaymentProcessorRegistry` designed now; Stripe + Fake ship; webhook routing by path | `add-payment-processor-registry` |
| #10 Raw event hatch | `PayRawWebhookEvent` always published | `add-payments-core` (edited) |
| #11 Charge denormalization | Card snapshot + metadata persisted on `PayCharge` via `StripeSyncMapper` | `add-payments-stripe` (edited) |
| #12 Customer tax/address | Deferred; noted in Non-Goals (tax) — address can ride `CustomerParams` later | `project.md` |
| #13 Async webhook processing | Deferred; `PayWebhookEventLog` + admin retry cover the need for v1 | `add-admin-ui` |
| #14 Money exponent | `toMajorUnits()` / `format(Locale)` / exponent-correct `allocate` | `add-payments-core` (edited) |
| #15 PDF / Connect / metered / admin | PDF, Connect, metered → explicit Non-Goals. **Admin UI → now IN** | `project.md`, `add-admin-ui` |
| Ambiguity: OAuth2 scope | Login only (client); no authorization server in v1 | `project.md` |
| Extra: admin UI | Server-rendered Thymeleaf, `pay-admin` module, authority-guarded, refund/subscription/webhook-retry actions, audit-logged | `add-admin-ui` |

### Pre-implementation review follow-ups (2026-08)

| Item | Resolution | Change(s) |
|---|---|---|
| #11 charge denormalization | Card brand/last4/exp + metadata snapshot persisted on `PayCharge` via `StripeSyncMapper` | `add-payments-stripe`, `add-payments-autoconfigure` (schema) |
| Price display / MRR data source | New **`PayPrice`** entity; `syncPrice` upserts it | `add-payments-core`, `add-payments-stripe`, `add-admin-ui` |
| `pay-mail` leaking a Spring Boot dep to `pay-auth` | `compileOnly` `spring-boot-autoconfigure` in `pay-mail` | `add-billing-notifications` |
| OIDC vs OAuth2 (Google is OIDC; GitHub needs `/user/emails`) | `PayOidcUserService` + `PayOAuth2UserService` sharing `PayOAuthLinker` | `add-auth`, `add-auth-autoconfigure` |
| Webhook stale-event guard needs a marker | Per-entity nullable `lastEventAt` column | `add-webhook-state-sync`, `add-payments-autoconfigure` (schema) |
| Version currency | Spring Boot 3.3.4 kept (EOL, deliberate); **stripe-java 33.x + `StripeClient`**; Java 21; Apache-2.0; repo `github.com/CarlNaddy/spring-boot-starter-pay` | `project.md`, `bootstrap-build-toolchain`, `add-payments-stripe`, `add-ci-and-publishing` |
| id strategy / remember-me | UUIDv7 (`@UuidGenerator(style=TIME)`); hash-based remember-me | `add-payments-core`, `add-auth`, `add-auth-autoconfigure` |

The rest of this document is the original review, kept for context.

---

## Verdict

- **For the scope written in `spring-boot-starter-pay-SPEC.md`: yes, it is implementable.**
  Entities, the `PaymentProcessor` SPI, the Stripe adapter, autoconfiguration, the
  webhook endpoint, and the auth flows all have testable requirements and
  task-level breakdowns that trace back to SPEC sections.

- **For actual Pay-gem parity: no, not yet.**
  The SPEC itself scoped out several things Pay does, and the openspec docs add a
  few structural gaps and ambiguities that would stall implementation. See below.

---

## What is solidly covered

- Polymorphic customer ownership (`ownerType` / `ownerId`), any key type
- One-off charge + full/partial refund with status transitions
- Subscription create / swap plan / cancel (at period end or now) / trial
- `SetupIntent` (save a card without charging), price sync, list invoices
- Webhook signature verification, raw-body preservation, idempotency (`409` on
  replay), normalized `PayWebhookEvent` → Spring `ApplicationEvent`
- Fail-fast config validation, Micrometer metrics, Actuator health indicator
- In-jar Flyway migrations, both schemas
- Password auth, email verification, password reset, account lockout, OAuth2
  **login** (client), the optional user → customer bridge

---

## Gaps vs. the Pay gem

| # | Missing capability | Severity | Notes |
|---|---|---|---|
| 1 | **Webhook → local-DB sync.** `PayEventDispatcher` only looks up an *existing* local row by `processorId` and republishes an event; nothing writes. A plan change, renewal (period advance), `past_due`, or dashboard cancellation on Stripe never updates the local `PaySubscription` / `PayCharge`. | **High** — this is Pay's core value (a local mirror) | Needs a `StripeSubscription.sync` / `StripeCharge.sync` writer path invoked by webhooks. |
| 2 | **Who persists `PayCharge` / `PaySubscription` / `PayInvoice` / `PayPaymentMethod`?** `createCustomer` saves via repo; `charge` / `subscribe` / `refund` just `new` the entity and return it. No task says `repository.save(...)`. The dispatcher assumes the rows already exist. | **High** — ambiguity blocks implementation | Decide: SPI persists, or a service layer persists. Must be explicit. |
| 3 | **Stripe Checkout Sessions** (`checkout(mode: payment \| subscription \| setup)`). Not in the SPI or any spec. | **High** — primary onboarding path for many Pay apps | Add `createCheckoutSession`. |
| 4 | **Stripe Billing Portal** session (self-service plan / payment management). Absent. | **High** | Add `createBillingPortalSession`. |
| 5 | **Billing / transactional emails** — receipt, refund, `payment_action_required`, `subscription_trial_will_end`. The email abstraction in `add-auth` is auth-only. | Medium–High | SPEC defers *dunning sequences* but not receipts / action-required. |
| 6 | **Fake / test processor for consumers** (`Pay::FakeProcessor`) so downstream apps test subscription flows offline. Docs only use WireMock for this library's own tests. | Medium | Ship a `FakePaymentProcessor` bean behind a property. |
| 7 | **Generic trials without a payment method** (a local subscription in `TRIALING` with no processor call). `subscribe` always calls Stripe. | Medium | |
| 8 | **Subscription ops**: `resume` (un-cancel within grace period), `pause` / `unpause`, quantity change, multi-item / multi-price subscriptions, `onGracePeriod()` helper. SPI has only `cancel` + `swapPlan`. | Medium | |
| 9 | **Multi-processor story.** SPI has `name()` and the webhook path is `/{processor}`, but autoconfig registers exactly one `PaymentProcessor` (`@ConditionalOnMissingBean`). No registry, no per-customer processor selection, no per-processor webhook routing. | Medium (low for Stripe-only v1) | SPEC says the architecture should support it. |
| 10 | **Raw-event escape hatch.** `PayWebhookEvent.Type.UNKNOWN` → "publishes nothing." Pay still lets you subscribe to any provider event. | Medium | Also publish a generic `PayRawWebhookEvent`. |
| 11 | **Charge denormalization**: card brand / last4 / exp snapshot, `metadata`, `lineItems`, `applicationFeeAmount` stored *on the charge* (Pay does this because the PM can be deleted later). | Low–Medium | |
| 12 | **Customer fields**: billing address, tax IDs, `automatic_tax`. `CustomerParams` is `ownerType / ownerId / email / name`. | Low–Medium | |
| 13 | **Async webhook processing** (store-then-process from `pay_webhook_event_log`). Current design processes synchronously in the controller. | Low | `PayWebhookEventLog` exists; the processing loop does not. |
| 14 | **Money**: zero-decimal (JPY) / 3-decimal (BHD) currency-exponent handling for formatting and major-unit conversion is not a scenario. | Low | |
| 15 | **PDF receipts / invoices, Stripe Connect / marketplace, metered billing, admin UI.** | Out of scope | SPEC §1.2 / §9 explicitly defers these — fine, but they are part of "standard Pay," so name them as non-goals in `project.md`. |

---

## Ambiguities that would block a builder today

- **Persistence ownership** (gap #2) — the single most important thing to resolve.
- **`subscribe()` return contract** — persisted entity or transient? The scaffold
  is inconsistent (`createCustomer` saves, `subscribe` does not).
- **"OAuth2" meaning** — the docs cover OAuth2 **login** (consuming Google /
  GitHub / OIDC). If you also mean *issuing* OAuth2 tokens for your own API
  (Authorization Server / resource-server mode), that is unspecified and SPEC
  §1.2 deferred it.
- **Local subscription keying** — Pay keys subscriptions by a `name` ("default",
  "pro") with "one active per name." `PaySubscription.name` exists but the
  convention is not specified.

---

## Decisions needed

1. **Is webhook → local-state sync in v1?** (Recommended: yes — it is the point of Pay.)
2. **Checkout Sessions + Billing Portal in v1?** (Recommended: yes to both.)
3. **Billing emails in v1** — receipts + `payment_action_required` at minimum?
4. **Ship a `FakePaymentProcessor`** for consumer testing?
5. **OAuth2**: login only, or also an authorization / resource server?
6. **Multi-processor**: design the registry now (Stripe-only impl), or defer entirely?

---

## Recommended next actions

Add four change proposals and tighten two existing ones:

- **New changes**
  - `add-webhook-state-sync` — writer path that mirrors processor state into the
    local tables on webhook receipt
  - `add-stripe-checkout-and-portal` — `createCheckoutSession` +
    `createBillingPortalSession`
  - `add-billing-notifications` — receipt / refund / payment-action-required /
    trial-ending emails, reusing the `pay-auth` email abstraction pattern
  - `add-fake-processor` — `FakePaymentProcessor` for downstream app tests
- **Modify existing changes**
  - `add-payments-core` — pin persistence ownership; add `resume` / `pause` /
    quantity; publish a raw `PayRawWebhookEvent`; add `Money` currency-exponent
    scenarios
  - `add-payments-stripe` — add the sync methods and the checkout / portal calls
- **Update `project.md`** — list the Pay features intentionally excluded (PDF
  receipts, Connect, metered billing, admin UI) under an explicit Non-Goals
  heading
