## Context
`pay-auth` ships session-based auth flows as a library, usable with or without the
payments starter. It must not pull in `spring-boot-autoconfigure` (that is
`pay-auth-autoconfigure`'s job) yet still integrate with Spring Security's event
model and Spring's mail support.

## Goals / Non-Goals
- **Goals:** complete register → verify → login, password reset, account lockout,
  change-password, OAuth2 account linking, and a swappable email transport with a
  zero-config dev default.
- **Non-Goals:** JWT / stateless auth, a self-hosted authorization server,
  breach-API password checks, the `SecurityFilterChain` (autoconfigure module),
  the `PayCustomer` bridge (autoconfigure module).

## Decisions

### Decision: tokens stored in plaintext for v1, single-use, short TTL
Verification (24h) and reset (30m) tokens are random 256-bit url-safe strings
stored directly on `PayUser`. Hashing-at-rest is deferred to v1.1 and called out
in Javadoc + the security checklist. Single-use is enforced by clearing the
column on consumption.
- **Alternatives considered:** hash tokens now (SHA-256) — deferred only to keep
  v1 surface small; the column layout does not change when it lands.

### Decision: resend / reset rate limiting via a stored timestamp, not Bucket4j
SPEC §2.5 explicitly says "ship the simple version". Verification resend checks
`emailVerificationSentAt` (or reuses `emailVerificationExpiresAt - ttl`) against a
60s floor. No extra dependency.

### Decision: lockout driven by Spring Security authentication events
`PayLoginAttemptService` implements
`ApplicationListener<AbstractAuthenticationFailureEvent>` and
`ApplicationListener<AuthenticationSuccessEvent>`. This keeps counting logic out
of the `UserDetailsService`, which only *reads* `lockedUntil` /
`failedLoginAttempts` when building `UserDetails`. Requires the autoconfigure
module to publish an `AuthenticationEventPublisher` (default does).
- **Alternatives considered:** a custom `AuthenticationProvider` wrapper —
  rejected: more invasive, harder for a host app to keep alongside its own.

### Decision: no user enumeration anywhere
`register` returns `409` only for a genuine duplicate (unavoidable, and matches
common UX); `login` failures are always the generic bad-credentials message;
`password-reset/request` always returns `202`; `resend` always returns void.
Locked accounts get "temporarily locked", not "wrong password".

### Decision: email transport selected by the autoconfigure module, interface here
`pay-auth` defines `PayEmailSender` + both implementations but wires neither.
`PayAuthMailAutoConfiguration` (in `add-auth-autoconfigure`) picks
`SmtpPayEmailSender` when `spring.mail.host` is set, else `LoggingPayEmailSender`.
`LoggingPayEmailSender` is a legitimate transport-less implementation for local
dev, not a test mock — it is on the main classpath and documented as such.

### Decision: OAuth2 email auto-link only when provider marks the email verified
`linkToExistingAccountByEmail` runs only if userinfo carries `email_verified ==
true` (Google/OIDC) or the provider guarantees verified primary email (GitHub).
Otherwise a distinct account is created, avoiding account takeover via an
unverified matching email.

### Decision: Team entities ship but are inert
`PayTeam`/`PayTeamMembership` exist so `CustomerParams.ownerType == "PayTeam"`
works out of the box, but no flow creates or requires them. Resolves SPEC open
decision #1.

## Risks / Trade-offs
- Plaintext tokens are a known, time-boxed weakness — mitigated by TTL,
  single-use, and TLS assumptions; tracked for v1.1.
- Relying on Spring Security events means a host app that replaces the auth
  manager without event publishing loses lockout; documented.

## Migration Plan
Independent of the payments track. The auth Flyway files physically land via
`add-auth-autoconfigure` but their schema is specified here; sequence that change
immediately after.

## Open Questions
- Whether `GET /pay/auth/verify` should render an HTML page or only redirect —
  default to redirect (`302`) with a query flag; a host app can intercept.
