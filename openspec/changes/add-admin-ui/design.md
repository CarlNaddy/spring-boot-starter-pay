## Context
An opt-in operator UI for billing. It reads the local mirror the sync writer keeps
current and performs a small set of processor actions. It must not force a
frontend build, must not depend on `pay-auth`, and must coexist with whatever
security the host app already runs.

## Goals / Non-Goals
- **Goals:** browse every `pay-*` entity; refund / cancel / swap / resume / pause;
  retry a stored webhook; audit every mutation; one property to gate access; zero
  external assets.
- **Non-Goals:** user/role management, analytics beyond simple counts, editing
  entities directly, multi-processor onboarding wizards, a REST API (chosen: HTML
  only), i18n of the admin chrome (English v1), PDF export.

## Decisions

### Decision: server-rendered Thymeleaf, self-contained assets
Matches the demo app and the rest of the starter. No npm, no bundler, no CDN —
one `admin.css`, progressive-enhancement JS only. Keeps the module a plain jar and
CSP-friendly.
- **Alternatives considered:** JSON API + SPA — rejected: forces adopters to build
  and host a frontend; contradicts "drop-in".

### Decision: path-scoped `SecurityFilterChain` with high precedence
`http.securityMatcher(path + "/**")` + `@Order(HIGHEST_PRECEDENCE + 20)` means the
admin chain only claims its own routes and runs before the app's catch-all chain.
It authorizes (`hasAuthority`) but does not define authentication — the app's
existing login (form, OAuth2, `pay-auth`, SSO, anything) still applies.
- **Alternatives considered:** contribute `authorizeHttpRequests` rules into the
  app's chain — rejected: can't do that without owning the chain; brittle ordering.
- **Alternatives considered:** require `pay-auth` and a `PayUser` role — rejected:
  couples payments admin to the auth starter, breaking the independence rule.

### Decision: authority name is configurable, matched loosely
`pay.admin.required-authority` defaults to `ROLE_PAY_ADMIN`. The check accepts
both `ROLE_PAY_ADMIN` and a bare `PAY_ADMIN`/custom string so apps using
non-`ROLE_` authorities work.

### Decision: every mutation is audited to `pay_admin_audit_log`
Refunds and cancellations are real money/state changes. A dedicated append-only
table (actor, action, target, JSON details, timestamp) gives operators and
auditors a trail independent of provider logs. Ships its own migration set
(`db/migration/pay_admin`) so an app can adopt the admin module without the
audit table if it truly opts out (documented, not recommended).

### Decision: `read-only` mode
`pay.admin.read-only=true` disables all action routes (`403`) and hides the
buttons — for environments where the UI is for visibility only, or for a
gradual rollout.

### Decision: webhook retry re-runs sync + dispatch from the stored payload
The retry action reuses `PayStateSynchronizer` and `PayEventDispatcher` against
`PayWebhookEventLog.payload`. Because sync is idempotent and order-guarded
(`add-webhook-state-sync`), a retry is safe even if the original eventually
succeeded.

### Decision: MRR is approximate and labelled
"MRR" = Σ (active subscription unit amount × quantity), normalised to monthly from
the stored interval. It is a display convenience, not accounting; the UI labels it
"approx".

## Risks / Trade-offs
- A misconfigured authority could expose billing data — mitigated by a secure
  default, a startup log line stating the effective path + authority, and a test.
- Thymeleaf + webmvc are pulled into any app that adds the module — acceptable, it
  is explicitly opt-in and separate from `pay-starter`.
- Action buttons perform irreversible processor calls — mitigated by POST-only,
  CSRF, a confirm step, `read-only` mode, and the audit log.

## Migration Plan
Adds `db/migration/pay_admin/V1__create_pay_admin_tables.sql`. App must add
`classpath:db/migration/pay_admin` to `spring.flyway.locations` (documented in the
module README, same pattern as `pay`/`pay_auth`).

## Open Questions
- Whether to expose a "resync customer from processor" bulk action (pull all
  subscriptions/charges for one customer) — attractive, deferred to a follow-up
  unless it falls out cheaply from the webhook-retry plumbing.
