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
- **PayOAuth2UserService** — keep; only auto-link by email when the provider
  marks it verified.
- **Email abstraction** — `PayEmailSender` interface, `SmtpPayEmailSender`
  (`JavaMailSender`), `LoggingPayEmailSender` (dev fallback, real transport-less
  impl); plain-text + Thymeleaf templates under `templates/pay-auth/`.
- **Web** — `PayRegistrationController`, `PayEmailVerificationController` (`GET
  /pay/auth/verify`), `PayPasswordResetController` (request/confirm),
  `PayAccountController` (`GET /pay/auth/me`, `POST /pay/auth/change-password`);
  request/response DTOs as validated Java records.

## Impact
- Affected specs: `auth` (new)
- Affected code: all of `pay-auth/src/main/java/dev/payspring/auth/**`, new
  `email/`, `web/dto/`, `token/` packages, resources
  (`templates/pay-auth/`, `common-passwords.txt`), the auth Flyway migration
  (file shipped from `pay-auth-autoconfigure`, schema defined here),
  `pay-auth/build.gradle.kts` (spring-tx, thymeleaf, spring-context-support)
- Independent of the payments changes; the bridge is in `add-auth-autoconfigure`.
