## 1. Entities
- [x] 1.1 `PayUser`: add `name`, `failedLoginAttempts` (int, default 0), `lockedUntil` (Instant, nullable), `passwordResetToken` + `passwordResetExpiresAt`, `emailVerificationToken` + `emailVerificationExpiresAt`; keep `email` (unique, ci), `passwordHash` (nullable), `emailVerified`, `roles`
- [x] 1.2 Helper methods: `isLocked(Instant now)`, `registerFailedLogin(max, duration)`, `clearLoginFailures()`, `startEmailVerification(token, ttl)`, `completeEmailVerification()`, `startPasswordReset(token, ttl)`, `completePasswordReset(hash)`
- [x] 1.3 `PayTeam`: `id`, `name`, `@ManyToOne PayUser ownerUser`, `createdAt`
- [x] 1.4 `PayTeamMembership`: `@ManyToOne PayTeam`, `@ManyToOne PayUser`, `TeamRole` enum (`OWNER`/`ADMIN`/`MEMBER`), unique `(team_id, user_id)`
- [x] 1.5 UUIDv7 ids (`@UuidGenerator(style = TIME)`) on every auth entity
- [x] 1.6 Javadoc on every entity + non-obvious field

## 2. Token support
- [x] 2.1 `SecureTokens.urlSafe(int bytes)` using `SecureRandom` + base64url (no padding); default 32 bytes
- [x] 2.2 Store only the token (v1) — document that hashing at rest is a v1.1 hardening
- [x] 2.3 `common-passwords.txt` resource (~10k entries) loaded once into a `Set` at startup

## 3. Registration
- [x] 3.1 `PayRegistrationService.register(email, rawPassword)`: reject if email exists (`EmailAlreadyRegisteredException`); validate password (`>=12`, not in blocklist) → `WeakPasswordException`
- [x] 3.2 Encode with the injected `PasswordEncoder` (bcrypt cost 12); persist `PayUser` with `emailVerified=false`
- [x] 3.3 Publish `PayUserRegisteredEvent`; call `PayEmailVerificationService.start(user)` to generate the token and send the email
- [x] 3.4 `@Transactional`; email send happens after commit (via `PayEmailVerificationService` using `@TransactionalEventListener` or explicit ordering)

## 4. Email verification
- [x] 4.1 `start(PayUser)`: set token + `emailVerificationExpiresAt = now + ttl` (`pay.auth.email-verification-token-ttl`, default 24h); send `verification` email
- [x] 4.2 `verify(token)`: look up by token; reject if missing/expired (`InvalidTokenException`); set `emailVerified=true`, clear token; idempotent-safe on already-verified
- [x] 4.3 `resend(email)`: if the account exists and is unverified and the last send was `>60s` ago, regenerate + resend; always return void (no enumeration); `>60s` window from a stored timestamp
- [x] 4.4 Unit tests: happy path, expired token, unknown token, resend rate limit

## 5. Password reset
- [x] 5.1 `requestReset(email)`: always returns normally; if the account exists, set `passwordResetToken` + `passwordResetExpiresAt = now + 30m` and send `password-reset` email
- [x] 5.2 `resetPassword(token, newPassword)`: validate token present + unexpired + single-use; validate new password strength; encode + set; clear token; clear login failures / `lockedUntil`
- [x] 5.3 Unit tests: unknown email is silent, token single-use, expiry enforced, weak new password rejected

## 6. Lockout
- [x] 6.1 `PayLoginAttemptService` listens for `AbstractAuthenticationFailureEvent` (bad credentials) and `AuthenticationSuccessEvent`
- [x] 6.2 On failure: increment `failedLoginAttempts`; if `>= pay.auth.lockout.max-attempts` (default 5) within the window, set `lockedUntil = now + pay.auth.lockout.lockout-duration` (default 15m)
- [x] 6.3 On success: clear counters and `lockedUntil`
- [x] 6.4 Window semantics: reset the counter if the last failure was older than the lockout duration

## 7. UserDetailsService
- [x] 7.1 `loadUserByUsername(email)`: 404 → `UsernameNotFoundException` with a generic message
- [x] 7.2 `passwordHash == null` → `UsernameNotFoundException` ("sign in with a linked provider")
- [x] 7.3 Build `UserDetails` with `accountLocked = user.isLocked(now)` and `disabled = requireEmailVerification && !emailVerified`
- [x] 7.4 Map `roles` to authorities

## 8. OAuth2 / OIDC linking
- [x] 8.1 Extract the shared find-or-link logic into `PayOAuthLinker` (used by both services): (provider, subject) lookup first; link by email only when the email is verified; else create a fresh `PayUser` (`emailVerified=true`) and publish `PayUserRegisteredEvent`
- [x] 8.2 `PayOidcUserService extends OidcUserService` — for Google / generic OIDC; read `email` + `email_verified` from the OIDC user info / ID token claims
- [x] 8.3 `PayOAuth2UserService extends DefaultOAuth2UserService` — for GitHub and other plain OAuth2; if `email` is absent or `email_verified` unknown, call the provider's email endpoint (GitHub `GET /user/emails`) with the access token to get the verified primary address; fail with `OAuth2AuthenticationException` if none
- [x] 8.4 Both return the framework user object unchanged; linking is a side effect
- [x] 8.5 `PayUserRegisteredEvent` published only on genuine user creation, from `PayOAuthLinker`

## 9. Email (consume `pay-mail`)
- [x] 9.1 Add `api(project(":pay-mail"))`; do not define a sender interface here
- [x] 9.2 Auth templates `verification.txt`/`.html`, `password-reset.txt`/`.html` under `templates/pay/mail/`, registered with `PayMailTemplates`
- [x] 9.3 `PayAuthMailService` (thin) builds the `PayEmail` from a template + model and calls the injected `PayEmailSender`
- [x] 9.4 Action links built from `pay.auth.base-url` + path (`/pay/auth/verify?token=...`)
- [x] 9.5 `PayEmailVerificationService` / `PayPasswordResetService` depend on `PayAuthMailService`, not on a raw sender

## 10. Web layer
- [x] 10.1 DTOs as records with Bean Validation: `RegisterRequest(@Email email, @Size(min=12) password)`, `PasswordResetRequest(@Email email)`, `PasswordResetConfirm(@NotBlank token, @Size(min=12) newPassword)`, `ChangePasswordRequest(@NotBlank currentPassword, @Size(min=12) newPassword)`
- [x] 10.2 `PayRegistrationController` `POST /pay/auth/register` → `201` + minimal body; `409` on duplicate; `422` on weak password
- [x] 10.3 `PayEmailVerificationController` `GET /pay/auth/verify?token=` → `302` to `pay.auth.post-verification-redirect` on success; `400` view/body on invalid
- [x] 10.4 `PayPasswordResetController` `POST /pay/auth/password-reset/request` → always `202`; `POST /pay/auth/password-reset/confirm` → `204` on success, `400` on bad token
- [x] 10.5 `PayAccountController` `GET /pay/auth/me` (authenticated) → email/name/roles/emailVerified; `POST /pay/auth/change-password` → `204`, re-checks current password
- [x] 10.6 A `@RestControllerAdvice` maps the auth exceptions to the status codes above with non-enumerating messages

## 11. Migration schema (file lives in pay-auth-autoconfigure resources)
- [x] 11.1 Define `db/migration/pay_auth/V1__create_pay_auth_tables.sql`: `pay_users` (all columns from 1.1), `pay_oauth_identities`, `pay_teams`, `pay_team_memberships`
- [x] 11.2 `V2__pay_auth_indexes.sql`: unique nullable indexes on `password_reset_token` and `email_verification_token`; ci-unique index on `email`
- [x] 11.3 Coordinate physical placement with `add-auth-autoconfigure` (that change owns the module resources dir)

## 12. Build & tests
- [x] 12.1 `pay-auth/build.gradle.kts`: add `api("org.springframework:spring-tx")`, `optional`/`compileOnly` `spring-context-support` + `spring-boot-starter-mail` types + `thymeleaf`; keep no Spring Boot autoconfigure dep
- [x] 12.2 Unit tests for every service (≥80% line coverage for `pay-auth`)
- [x] 12.3 `./gradlew :pay-auth:build` green
- [x] 12.4 `openspec validate --strict` passes

## Notes

- **1.1a verified:** `./gradlew :pay-auth:dependencies --configuration compileClasspath`
  shows no `spring-boot-autoconfigure` / `spring-boot-starter-*`. Mail support and
  Thymeleaf reach `pay-auth` only through `pay-mail` (which keeps them
  `compileOnly`); OIDC support adds `spring-security-oauth2-jose`.
- **Task 3.4 (after-commit email):** `register()` publishes `PayUserRegisteredEvent`
  inside its transaction; `PayEmailVerificationService.onUserRegistered` is a
  `@TransactionalEventListener(AFTER_COMMIT, fallbackExecution = true)` that sends
  the first verification email only for an unverified user (so OAuth-provisioned
  users, which reuse the same event, are skipped).
- **Task 5 (rebase pay-auth):** `pay-auth` now `api(project(":pay-mail"))` and
  ships only `verification` / `password-reset` templates. Removing the sender bean
  from `pay-auth-autoconfigure` is `add-auth-autoconfigure`'s task — that module's
  scaffold still calls the pre-rewrite `pay-auth` API and does not compile until
  `add-auth-autoconfigure` rebuilds it. This change's bar is `:pay-auth:build`
  (green, 47 tests, 85% line coverage).
- **Task 11:** `V1__create_pay_auth_tables.sql` + `V2__pay_auth_indexes.sql`
  (ci-unique email via `lower(email)`, partial-unique token indexes) live in
  `pay-auth-autoconfigure/src/main/resources/db/migration/pay_auth/`.
- The OAuth2/OIDC services expose a package-private `link(...)` seam so the
  linking logic is unit-tested without a live provider round-trip; the GitHub
  `/user/emails` fallback is covered with `MockRestServiceServer`.
