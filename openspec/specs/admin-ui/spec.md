# admin-ui Specification

## Purpose
An opt-in, server-rendered operator UI (`pay-admin` / `pay-admin-autoconfigure`) for browsing every billing entity and performing audited refund, subscription, and webhook-retry actions — guarded by a configurable Spring Security authority, path-scoped, and with no dependency on `pay-auth`.

## Requirements

### Requirement: Opt-in, self-contained admin module
The admin UI SHALL ship as `pay-admin` / `pay-admin-autoconfigure`, absent from
`pay-starter`, and SHALL render server-side with no external asset requests (no
CDN, no bundler). Adding `pay-admin-autoconfigure` and setting no properties SHALL
mount it at `/pay/admin`.

#### Scenario: Default mount
- **WHEN** an app adds `pay-admin-autoconfigure` and starts
- **THEN** `GET /pay/admin` is served by the admin UI
- **AND** every admin page loads with zero requests to external hosts

#### Scenario: Not pulled by the payments starter
- **WHEN** an app depends only on `pay-starter`
- **THEN** no admin routes are mapped and Thymeleaf/webmvc admin classes are absent

### Requirement: Authority-guarded, auth-mechanism agnostic
All routes under `pay.admin.path` SHALL require `pay.admin.required-authority`
(default `ROLE_PAY_ADMIN`, matched with or without the `ROLE_` prefix). The admin
module SHALL NOT depend on `pay-auth` and SHALL NOT define a login mechanism — it
relies on the host application's existing authentication.

#### Scenario: Unauthenticated
- **WHEN** an anonymous request hits `/pay/admin`
- **THEN** it is redirected to the app's authentication entry point (or `401` for an XHR)

#### Scenario: Authenticated without the authority
- **WHEN** a logged-in user lacking the required authority requests `/pay/admin`
- **THEN** the response is `403`

#### Scenario: Custom path and authority
- **WHEN** `pay.admin.path=/ops/billing` and `pay.admin.required-authority=billing-admin`
- **THEN** the UI is served under `/ops/billing` and requires the `billing-admin` authority
- **AND** a startup log line states the effective path and authority

#### Scenario: Composes with the app's security
- **WHEN** the host app has its own `SecurityFilterChain` for non-admin routes
- **THEN** both chains apply, admin routes are guarded, and non-admin routes are unaffected

### Requirement: Browse every billing entity
The UI SHALL provide paginated, filterable lists and detail views for customers,
subscriptions, charges, invoices, payment methods, and webhook events, plus a
dashboard of active-subscription count, approximate MRR, 30-day charge totals by
status, and unprocessed/failed webhook count.

#### Scenario: Customer detail aggregation
- **WHEN** an admin opens a customer with charges and subscriptions
- **THEN** the page lists that customer's charges, subscriptions, payment methods, and invoices

#### Scenario: Webhook payload viewer
- **WHEN** an admin opens a webhook event
- **THEN** the raw stored payload and processing status are shown

#### Scenario: MRR is labelled approximate
- **WHEN** the dashboard renders MRR
- **THEN** it is computed from `PayPrice` amounts joined on active subscriptions, normalised to monthly
- **AND** it is presented as an approximate figure
- **AND** subscriptions whose price has no `PayPrice` row are counted and shown as excluded

### Requirement: Guarded, audited actions
The UI SHALL support, as POST-only CSRF-protected actions: refund a charge (full
or partial), cancel a subscription (now or at period end), swap plan, resume,
pause, and unpause. Every action SHALL call the processor selected for that
customer via `PaymentProcessorRegistry` and SHALL write a `pay_admin_audit_log`
row (actor, action, target, JSON details, timestamp).

#### Scenario: Refund
- **WHEN** an admin submits a partial refund for a charge
- **THEN** `PaymentProcessor.refund` is called with that amount
- **AND** the charge's `amountRefunded`/`status` update
- **AND** an audit row records the actor, `refund`, the charge id, and the amount

#### Scenario: Swap plan
- **WHEN** an admin swaps a subscription to a new price id
- **THEN** `PaymentProcessor.swapPlan` is called and the subscription reflects the new price
- **AND** an audit row is written

#### Scenario: CSRF required
- **WHEN** an action is POSTed without a valid CSRF token
- **THEN** the response is `403` and nothing changes

### Requirement: Webhook retry
The UI SHALL let an admin re-process a stored webhook event, re-running
`PayStateSynchronizer` and `PayEventDispatcher` from the persisted payload. A
retry SHALL be safe to perform more than once.

#### Scenario: Retry a previously failed webhook
- **WHEN** an admin retries a webhook that failed to process earlier
- **THEN** sync and dispatch run again from the stored payload
- **AND** an audit row records the retry
- **AND** a second retry does not corrupt state

### Requirement: Read-only mode
When `pay.admin.read-only=true`, all action routes SHALL return `403` and action
controls SHALL be absent from the rendered HTML; browse views SHALL still work.

#### Scenario: Read-only deployment
- **WHEN** `pay.admin.read-only=true`
- **THEN** the dashboard and all list/detail views render
- **AND** `POST /pay/admin/charges/{id}/refund` returns `403`
- **AND** no refund/cancel/swap buttons appear in the HTML

### Requirement: Audit schema shipped in-jar
`pay-admin-autoconfigure` SHALL ship
`db/migration/pay_admin/V1__create_pay_admin_tables.sql` creating
`pay_admin_audit_log` with indexes on `(target_type, target_id)` and `at`, and an
`/audit` view listing entries.

#### Scenario: Migration on empty database
- **WHEN** Flyway runs `db/migration/pay_admin` against an empty PostgreSQL database
- **THEN** `pay_admin_audit_log` is created with the two indexes
