## Why
`pay-auth-autoconfigure` turns `pay-auth` into a drop-in starter: a sensible
default `SecurityFilterChain`, mail transport selection, the optional
`PayUser → PayCustomer` bridge, and the auth Flyway migrations in-jar (SPEC §2.6,
§3.2). The scaffold has a thin security chain (no remember-me, no logout, no
generic-error handling) and the bridge, but no mail autoconfig, no bean wiring
for the new services, and no migrations for the new columns/tables.

## What Changes
- **PayAuthProperties** — complete the namespace: `post-verification-redirect`,
  `password-reset-token-ttl`, `email-verification-token-ttl`, `lockout.max-attempts`,
  `lockout.lockout-duration`, `base-url`, keep `auto-security-config`,
  `require-email-verification`, `public-paths`. `@Validated`.
- **PayAuthAutoConfiguration** — declare beans for
  `PayEmailVerificationService`, `PayPasswordResetService`,
  `PayLoginAttemptService`, and the new controllers + `@RestControllerAdvice`.
- **PayAuthSecurityAutoConfiguration** — full chain: CSRF on (cookie repo),
  disabled only for `/pay/webhooks/**`; session-fixation protection; generic
  bad-credentials message (no enumeration); form login + `oauth2Login`; logout
  endpoint (`/pay/auth/logout`); remember-me wired but active only when
  `spring.security.remember-me.key` is set; `@ConditionalOnMissingBean`.
- **Mail** — the `PayEmailSender` selection (SMTP vs logging) now lives in
  `pay-mail`'s autoconfiguration (`add-billing-notifications`). This change only
  wires `PayAuthMailService` and registers the auth templates.
- **PayCustomerBridgeAutoConfiguration** — keep; verify it uses
  `findOrCreateCustomer` with an idempotency key and `AFTER_COMMIT`.
- **Migrations** — add `db/migration/pay_auth/V1__create_pay_auth_tables.sql`
  (schema from `add-auth`) and `V2__pay_auth_indexes.sql`.
- Register autoconfigs in `AutoConfiguration.imports` with correct ordering.

## Impact
- Affected specs: `auth-autoconfigure` (new)
- Affected code:
  `pay-auth-autoconfigure/src/main/java/dev/payspring/auth/autoconfigure/**`,
  `pay-auth-autoconfigure/src/main/resources/db/migration/pay_auth/*.sql`,
  `.../AutoConfiguration.imports`, `pay-auth-autoconfigure/build.gradle.kts`
- Depends on `add-auth`; the bridge additionally depends on `add-payments-core`.
