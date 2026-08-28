# auth Specification

## Purpose
The processor-independent authentication core (`pay-auth`): `PayUser`, a `UserDetailsService`, OIDC and OAuth2 user services, and the registration, email-verification, password-reset, and login-lockout flows — session-based, with no Spring Boot auto-configuration dependency.

## Requirements

### Requirement: Password registration with strength enforcement
`POST /pay/auth/register` SHALL create a `PayUser` with `emailVerified=false` only
when the email is unused and the password is at least 12 characters and not in the
shipped common-password blocklist. It SHALL publish `PayUserRegisteredEvent` and
trigger a verification email.

#### Scenario: Valid registration
- **WHEN** a new email and a 12+ char non-blocklisted password are submitted
- **THEN** a `PayUser` is persisted with `emailVerified=false`
- **AND** `PayUserRegisteredEvent` is published
- **AND** a verification email is sent after the transaction commits

#### Scenario: Weak password
- **WHEN** the password is shorter than 12 chars or appears in the blocklist
- **THEN** the response is `422` and no user is created

#### Scenario: Duplicate email
- **WHEN** the email already has an account
- **THEN** the response is `409`

### Requirement: Email verification flow
`PayEmailVerificationService` SHALL issue a single-use, time-limited token
(`pay.auth.email-verification-token-ttl`, default 24h). `GET /pay/auth/verify`
SHALL mark the account verified and redirect to
`pay.auth.post-verification-redirect` on success, and reject expired or unknown
tokens.

#### Scenario: Successful verification
- **WHEN** a valid, unexpired token is presented
- **THEN** `emailVerified` becomes true, the token is cleared
- **AND** the response is a `302` to the configured redirect

#### Scenario: Expired token
- **WHEN** the token is past its expiry
- **THEN** the response is `400` and the account stays unverified

#### Scenario: Resend rate limit
- **WHEN** `resend` is called twice within 60 seconds for the same account
- **THEN** the second call sends no email
- **AND** neither call reveals whether the account exists

### Requirement: Login gated on verification and lock state
`PayUserDetailsService` SHALL build `UserDetails` such that a login is rejected
while `lockedUntil` is in the future, and (when
`pay.auth.require-email-verification` is true) while `emailVerified` is false.
Password login for an account with no `passwordHash` SHALL be rejected with a
message directing the user to their linked provider.

#### Scenario: Unverified login blocked
- **WHEN** verification is required and an unverified user submits correct credentials
- **THEN** authentication fails with an "email not verified" style error, not "bad credentials"

#### Scenario: OAuth2-only account tries password login
- **WHEN** a user whose `passwordHash` is null submits a password
- **THEN** authentication fails with a "use your linked provider" message

### Requirement: Account lockout after repeated failures
`PayLoginAttemptService` SHALL lock an account for
`pay.auth.lockout.lockout-duration` (default 15m) after
`pay.auth.lockout.max-attempts` (default 5) consecutive bad-credential failures,
and SHALL clear the counters and lock on the next successful authentication.

#### Scenario: Fifth failure locks
- **WHEN** a user submits wrong credentials 5 times within the window
- **THEN** `lockedUntil` is set 15 minutes ahead
- **AND** a 6th attempt with the correct password is rejected as "temporarily locked"

#### Scenario: Success resets counters
- **WHEN** a user with 3 recorded failures authenticates successfully
- **THEN** `failedLoginAttempts` returns to 0 and `lockedUntil` is null

### Requirement: Password reset without user enumeration
`POST /pay/auth/password-reset/request` SHALL always respond `202`. When the email
exists it SHALL email a single-use token valid for
`pay.auth.password-reset-token-ttl` (default 30m).
`POST /pay/auth/password-reset/confirm` SHALL set the new password (subject to the
same strength rules), consume the token, and clear any lock.

#### Scenario: Request for an unknown email
- **WHEN** a reset is requested for an address with no account
- **THEN** the response is `202` and no email is sent

#### Scenario: Token is single-use
- **WHEN** a valid reset token is used once successfully and then reused
- **THEN** the second attempt responds `400`

#### Scenario: Reset clears a lock
- **WHEN** a locked user completes a password reset
- **THEN** `lockedUntil` and `failedLoginAttempts` are cleared

### Requirement: Change password for authenticated users
`POST /pay/auth/change-password` SHALL require an authenticated session, verify
the supplied current password, enforce strength on the new password, and respond
`204`.

#### Scenario: Wrong current password
- **WHEN** an authenticated user submits an incorrect current password
- **THEN** the response is `400` and the stored hash is unchanged

### Requirement: OAuth2 and OIDC login link or provision a PayUser
Social login SHALL be handled by two services sharing one linker:
`PayOidcUserService` (OIDC providers — Google, generic OIDC) and
`PayOAuth2UserService` (plain OAuth2 — GitHub). Both SHALL match an existing
account by (provider, subject) first, link by email only when the email is
verified, and otherwise create a new `PayUser` with `emailVerified=true` and
publish `PayUserRegisteredEvent`. For GitHub, the service SHALL call the
provider's email endpoint to obtain the verified primary address when it is not
in the userinfo response.

#### Scenario: Returning social user
- **WHEN** a user logs in again with the same provider and subject (via either service)
- **THEN** the existing `PayUser` is used and no new `PayUserRegisteredEvent` is published

#### Scenario: Unverified provider email does not auto-link
- **WHEN** a provider returns an email that matches a local account but is not marked verified
- **THEN** a separate new `PayUser` is created rather than linking

#### Scenario: GitHub verified email fetched separately
- **WHEN** a GitHub login's userinfo has no email
- **THEN** `PayOAuth2UserService` calls `GET /user/emails` with the token and uses the verified primary address

#### Scenario: No email obtainable
- **WHEN** neither userinfo nor the provider email endpoint yields an address
- **THEN** an `OAuth2AuthenticationException` is raised asking for the email scope

### Requirement: Auth emails rendered from templates and sent via pay-mail
`pay-auth` SHALL ship `verification` and `password-reset` templates (plain-text
plus optional Thymeleaf HTML) and send them through the shared `PayEmailSender`
from `pay-mail`. It SHALL NOT define its own sender interface or transport.

#### Scenario: No SMTP configured
- **WHEN** the app sets no `spring.mail.host`
- **THEN** verification and reset still "send" via `pay-mail`'s `LoggingPayEmailSender`
- **AND** the action link appears in the application log at INFO

#### Scenario: Templates carry the action link
- **WHEN** a verification email is built
- **THEN** the body contains `pay.auth.base-url` + `/pay/auth/verify?token=<token>`

### Requirement: Multi-tenant billing owner entities
`pay-auth` SHALL ship `PayTeam` and `PayTeamMembership` (`role` in `OWNER`,
`ADMIN`, `MEMBER`) so a `PayCustomer` owner can be a team. No auth flow SHALL
require a team to exist.

#### Scenario: Team as billing owner
- **WHEN** a `PayCustomer` is created with `ownerType="PayTeam"` and a team id
- **THEN** it persists and resolves with no additional configuration

#### Scenario: Auth works without teams
- **WHEN** an app uses `pay-auth` and never creates a `PayTeam`
- **THEN** registration, login, verification, and reset all function normally

### Requirement: Validated request DTOs and non-enumerating error mapping
All auth endpoints SHALL accept Java `record` DTOs annotated with Bean Validation
(`@Email`, `@Size(min=12)`, `@NotBlank`). A single `@RestControllerAdvice` SHALL
translate auth exceptions to the documented status codes with messages that do
not disclose account existence.

#### Scenario: Malformed registration body
- **WHEN** the request omits the password or sends a non-email address
- **THEN** the response is `400` with field-level validation errors
