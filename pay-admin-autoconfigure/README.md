# pay-admin-autoconfigure

Drop-in operator UI for `spring-boot-starter-pay`. Server-rendered Thymeleaf,
no frontend build, no CDN. **Opt-in** — it is not pulled by `pay-starter`.

```kotlin
dependencies {
    implementation("dev.payspring:pay-admin-autoconfigure:0.1.0")
}
```

Add the audit migration location to Flyway (same pattern as `pay` / `pay_auth`):

```properties
spring.flyway.locations=classpath:db/migration/pay,classpath:db/migration/pay_admin
```

With no further configuration the UI mounts at **`/pay/admin`** and every route
requires the authority **`ROLE_PAY_ADMIN`**. It authorizes only — your app's
existing login (form, OAuth2, `pay-auth`, SSO) still authenticates the user. The
module has **no dependency on `pay-auth`**.

## Configuration (`pay.admin.*`)

| Property | Default | Purpose |
|---|---|---|
| `enabled` | `true` | Master switch for the UI and its security chain. |
| `path` | `/pay/admin` | Base path for every admin route. |
| `required-authority` | `ROLE_PAY_ADMIN` | Authority required; matched with or without the `ROLE_` prefix. |
| `read-only` | `false` | Disable all actions (routes return `403`, buttons hidden). |
| `page-size` | `25` | Rows per page in list views. |

## What it does

- **Browse** customers, subscriptions, charges, invoices, payment methods and
  the webhook event log (paged, filterable), plus a dashboard (active
  subscriptions, approximate MRR, 30-day charge totals, unprocessed webhooks).
- **Act** (POST-only, CSRF-protected, confirmed, audited): refund a charge,
  cancel / swap / resume / pause / unpause a subscription, retry a stored webhook.
- **Audit** every mutation to `pay_admin_audit_log` (`/pay/admin/audit`).

The audit table can be skipped if you truly opt out of the migration, but then
the action routes fail on the first mutation — it is not recommended.
