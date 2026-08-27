## 1. Entities
- [ ] 1.1 `PayUser`: add `name`, `failedLoginAttempts` (int, default 0), `lockedUntil` (Instant, nullable), `passwordResetToken` + `passwordResetExpiresAt`, `emailVerificationToken` + `emailVerificationExpiresAt`; keep `email` (unique, ci), `passwordHash` (nullable), `emailVerified`, `roles`
- [ ] 1.2 Helper methods: `isLocked(Instant now)`, `registerFailedLogin(max, duration)`, `clearLoginFailures()`, `startEmailVerification(token, ttl)`, `completeEmailVerification()`, `startPasswordReset(token, ttl)`, `completePasswordReset(hash)`
- [ ] 1.3 `PayTeam`: `id`, `name`, `@ManyToOne PayUser ownerUser`, `createdAt`
- [ ] 1.4 `PayTeamMembership`: `@ManyToOne PayTeam`, `@ManyToOne PayUser`, `TeamRole` enum (`OWNER`/`ADMIN`/`MEMBER`), unique `(team_id, user_id)`
- [ ] 1.5 Javadoc on every entity + non-obvious field

## 2. Token support
- [ ] 2.1 `SecureTokens.urlSafe(int bytes)` using `SecureRandom` + base64url (no padding); default 32 bytes
- [ ] 2.2 Store only the token (v1) — document that hashing at rest is a v1.1 hardening
- [ ] 2.3 `common-passwords.txt` resource (~10k entries) loaded once into a `Set` at startup

## 3. Registration
- [ ] 3.1 `PayRegistrationService.register(email, rawPassword)`: reject if email exists (`EmailAlreadyRegisteredException`); validate password (`>=12`, not in blocklist) → `WeakPasswordException`
- [ ] 3.2 Encode with the injected `PasswordEncoder` (bcrypt cost 12); persist `PayUser` with `emailVerified=false`
- [ ] 3.3 Publish `PayUserRegisteredEvent`; call `PayEmailVerificationService.start(user)` to generate the token and send the email
- [ ] 3.4 `@Transactional`; email send happens after commit (via `PayEmailVerificationService` using `@TransactionalEventListener` or explicit ordering)

## 4. Email verification
- [ ] 4.1 `start(PayUser)`: set token + `emailVerificationExpiresAt = now + ttl` (`pay.auth.email-verification-token-ttl`, default 24h); send `verification` email
- [ ] 4.2 `verify(token)`: look up by token; reject if missing/expired (`InvalidTokenException`); set `emailVerified=true`, clear token; idempotent-safe on already-verified
- [ ] 4.3 `resend(email)`: if the account exists and is unverified and the last send was `>60s` ago, regenerate + resend; always return void (no enumeration); `>60s` window from a stored timestamp
- [ ] 4.4 Unit tests: happy path, expired token, unknown token, resend rate limit

## 5. Password reset
- [ ] 5.1 `requestReset(email)`: always returns normally; if the account exists, set `passwordResetToken` + `passwordResetExpiresAt = now + 30m` and send `password-reset` email
- [ ] 5.2 `resetPassword(token, newPassword)`: validate token present + unexpired + single-use; validate new password strength; encode + set; clear token; clear login failures / `lockedUntil`
- [ ] 5.3 Unit tests: unknown email is silent, token single-use, expiry enforced, weak new password rejected

## 6. Lockout
- [ ] 6.1 `PayLoginAttemptService` listens for `AbstractAuthenticationFailureEvent` (bad credentials) and `AuthenticationSuccessEvent`
- [ ] 6.2 On failure: increment `failedLoginAttempts`; if `>= pay.auth.lockout.max-attempts` (default 5) within the window, set `lockedUntil = now + pay.auth.lockout.lockout-duration` (default 15m)
- [ ] 6.3 On success: clear counters and `lockedUntil`
- [ ] 6.4 Window semantics: reset the counter if the last failure was older than the lockout duration

## 7. UserDetailsService
- [ ] 7.1 `loadUserByUsername(email)`: 404 → `UsernameNotFoundException` with a generic message
- [ ] 7.2 `passwordHash == null` → `UsernameNotFoundException` ("sign in with a linked provider")
- [ ] 7.3 Build `UserDetails` with `accountLocked = user.isLocked(now)` and `disabled = requireEmailVerification && !emailVerified`
- [ ] 7.4 Map `roles` to authorities

## 8. OAuth2 linking
- [ ] 8.1 Keep `PayOAuth2UserService`; add: only call `linkToExistingAccountByEmail` when the provider's userinfo marks the email verified (`email_verified` for Google/OIDC, always true for GitHub primary verified email); otherwise create a fresh account
- [ ] 8.2 Preserve the existing (provider, subject) lookup as the primary match
- [ ] 8.3 Publish `PayUserRegisteredEvent` only on genuine user creation

## 9. Email abstraction
- [ ] 9.1 `PayEmail` record: `to`, `subject`, `textBody`, `htmlBody` (nullable)
- [ ] 9.2 `PayEmailSender` interface: `void send(PayEmail email)`
- [ ] 9.3 `SmtpPayEmailSender` backed by `JavaMailSender`; sends multipart when `htmlBody` present
- [ ] 9.4 `LoggingPayEmailSender`: logs subject + text body + any action link at INFO; documented dev-only, real (not mock) no-transport impl
- [ ] 9.5 `PayMailTemplates`: render plain-text always, Thymeleaf HTML when the templating engine is available; templates `verification.*`, `password-reset.*` under `templates/pay-auth/`
- [ ] 9.6 Action links built from `pay.auth` base-url + path (`/pay/auth/verify?token=...`)

## 10. Web layer
- [ ] 10.1 DTOs as records with Bean Validation: `RegisterRequest(@Email email, @Size(min=12) password)`, `PasswordResetRequest(@Email email)`, `PasswordResetConfirm(@NotBlank token, @Size(min=12) newPassword)`, `ChangePasswordRequest(@NotBlank currentPassword, @Size(min=12) newPassword)`
- [ ] 10.2 `PayRegistrationController` `POST /pay/auth/register` → `201` + minimal body; `409` on duplicate; `422` on weak password
- [ ] 10.3 `PayEmailVerificationController` `GET /pay/auth/verify?token=` → `302` to `pay.auth.post-verification-redirect` on success; `400` view/body on invalid
- [ ] 10.4 `PayPasswordResetController` `POST /pay/auth/password-reset/request` → always `202`; `POST /pay/auth/password-reset/confirm` → `204` on success, `400` on bad token
- [ ] 10.5 `PayAccountController` `GET /pay/auth/me` (authenticated) → email/name/roles/emailVerified; `POST /pay/auth/change-password` → `204`, re-checks current password
- [ ] 10.6 A `@RestControllerAdvice` maps the auth exceptions to the status codes above with non-enumerating messages

## 11. Migration schema (file lives in pay-auth-autoconfigure resources)
- [ ] 11.1 Define `db/migration/pay_auth/V1__create_pay_auth_tables.sql`: `pay_users` (all columns from 1.1), `pay_oauth_identities`, `pay_teams`, `pay_team_memberships`
- [ ] 11.2 `V2__pay_auth_indexes.sql`: unique nullable indexes on `password_reset_token` and `email_verification_token`; ci-unique index on `email`
- [ ] 11.3 Coordinate physical placement with `add-auth-autoconfigure` (that change owns the module resources dir)

## 12. Build & tests
- [ ] 12.1 `pay-auth/build.gradle.kts`: add `api("org.springframework:spring-tx")`, `optional`/`compileOnly` `spring-context-support` + `spring-boot-starter-mail` types + `thymeleaf`; keep no Spring Boot autoconfigure dep
- [ ] 12.2 Unit tests for every service (≥80% line coverage for `pay-auth`)
- [ ] 12.3 `./gradlew :pay-auth:build` green
- [ ] 12.4 `openspec validate --strict` passes
