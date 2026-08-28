## Why
Operators need to see and act on billing state without writing SQL or opening the
Stripe dashboard for routine tasks. The Rails Pay gem has no admin UI (people bolt
on `madmin`/ActiveAdmin); shipping one is a deliberate value-add for this starter.
It must be opt-in, stack-light, and not couple to `pay-auth`.

## What Changes
- **New modules** `pay-admin` (Thymeleaf views, controllers, view services) and
  `pay-admin-autoconfigure` (mounts them, security, audit migration). Registered
  by `bootstrap-build-toolchain`, not on `pay-starter` — an app opts in with
  `implementation("dev.payspring:pay-admin-autoconfigure")`.
- **Read views** (server-rendered, paginated, searchable):
  - Dashboard: active subscriptions, MRR-ish (sum of active subscription unit
    amounts), charges last 30d by status, failed/critical webhooks count — all
    from the local tables + Micrometer.
  - Customers list + detail (owner, processor, email; nested charges,
    subscriptions, payment methods, invoices).
  - Subscriptions list/detail; Charges list/detail; Invoices list/detail.
  - Webhook event log with payload viewer and filter by type/status.
- **Actions** (v1, all confirmed + audited):
  - Refund a charge (full or partial) → `PaymentProcessor.refund`.
  - Subscription: cancel (now / at period end), swap plan, resume, pause/unpause.
  - Webhook retry: re-run `PayStateSynchronizer` + dispatch for a stored event.
- **Access control**: every route under `pay.admin.path` (default `/pay/admin`)
  requires the authority `pay.admin.required-authority` (default `ROLE_PAY_ADMIN`).
  A `pay-admin` `SecurityFilterChain` with a high `@Order` scopes itself to that
  path via `securityMatcher`, so it composes with the app's own chain (and with
  `pay-auth`'s) without conflict. No `pay-auth` dependency.
- **Audit**: every mutating action writes `pay_admin_audit_log`
  (`actor`, `action`, `target_type`, `target_id`, `details` JSON, `at`).
  Migration ships under `db/migration/pay_admin`.
- **CSRF** on, all action forms tokenised. Actions are POST-only.
- **Config**: `pay.admin.enabled` (default true when the module is present),
  `pay.admin.path`, `pay.admin.required-authority`, `pay.admin.read-only`
  (disables all actions), `pay.admin.page-size`.
- **Theming**: a single self-contained CSS file, no CDN, no JS build; progressive
  enhancement only.

## Impact
- Affected specs: `admin-ui` (new)
- Affected code: new `pay-admin/**`, `pay-admin-autoconfigure/**`,
  `db/migration/pay_admin/V1__create_pay_admin_tables.sql`, both module build
  files, `pay-admin-autoconfigure` `AutoConfiguration.imports`
- Depends on `add-payments-autoconfigure` (read models, registry) and
  `add-webhook-state-sync` (retry action + current data). Uses
  `add-payments-core` SPI for the mutating actions.
