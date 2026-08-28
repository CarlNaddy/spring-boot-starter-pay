## Why
`pay-auth` is the standalone auth building block: `PayUser`, the OAuth2 linking
service, and the full set of session-based flows — registration, email
verification, password reset, account lockout, change-password — plus a pluggable
email abstraction (SPEC §2.5, §5). The scaffold has `PayUser`, a registration
service, an OAuth2 service, and a `UserDetailsService` with no verification/reset/
lockout logic and no mailer.

## What Changes
- **PayUser** — add `name`, `failedLoginAttempts`, `lockedUntil`,
  `passwordResetToken` + `passwordResetExpiresAt`, `emailVerificationToken` +
  `emailVerificationExpiresAt`; keep `roles`, `emailVerified`, `passwordHash`
  (nullable for OAuth2-only).
- **PayTeam / PayTeamMembership** — new entities for multi-tenant billing owners
  (`role` = `OWNER`/`ADMIN`/`MEMBER`). Shipped, not forced.
- **PayRegistrationService** — password strength (min 12, common-password
  blocklist resource), create unverified user, publish `PayUserRegisteredEvent`,
  trigger verification email.
- **PayEmailVerificationService** — `generateToken`, `verify(token)`,
  `resend(email)` rate-limited to 1/60s per account (DB timestamp check).
- **PayPasswordResetService** — `requestReset(email)` (no enumeration),
  `resetPassword(token, newPassword)`; tokens single-use, 30-min TTL.
- **PayLoginAttemptService** — listeners for
  `AuthenticationFailureBadCredentialsEvent` / `AuthenticationSuccessEvent`; lock
  15 min after 5 failures within the window.
- **PayUserDetailsService** — enforce `isAccountNonLocked()` (from `lockedUntil`)
  and `isEnabled()` (from `emailVerified` when verification is required); reject
  password login for OAuth2-only accounts with a clear message.
- **OAuth2 / OIDC user services** — keep `PayOAuth2UserService` for OAuth2
  providers (GitHub — needs a `/user/emails` call to get the verified primary
  address) and add `PayOidcUserService extends OidcUserService` for OIDC
  providers (Google, generic OIDC — `email_verified` comes from the ID token).
  Both find-or-link a `PayUser`; auto-link by email only when the address is
  verified.
- **Email** — consume the shared `pay-mail` module (`PayEmailSender`, `PayEmail`,
  `PayMailTemplates`) introduced by `add-billing-notifications`; this change only
  adds the auth templates (`verification`, `password-reset`) under
  `templates/pay/mail/`. It does **not** define its own sender interface.
- **Web** — `PayRegistrationController`, `PayEmailVerificationController` (`GET
  /pay/auth/verify`), `PayPasswordResetController` (request/confirm),
  `PayAccountController` (`GET /pay/auth/me`, `POST /pay/auth/change-password`);
  request/response DTOs as validated Java records.

## Impact
- Affected specs: `auth` (new)
- Affected code: all of `pay-auth/src/main/java/dev/payspring/auth/**`, new
  `web/dto/`, `token/` packages, resources (`templates/pay/mail/`,
  `common-passwords.txt`), the auth Flyway migration (file shipped from
  `pay-auth-autoconfigure`, schema defined here), `pay-auth/build.gradle.kts`
  (`spring-tx`, `api(project(":pay-mail"))`)
- Depends on `add-billing-notifications` for the `pay-mail` module. Independent of
  the rest of the payments track; the bridge is in `add-auth-autoconfigure`.
