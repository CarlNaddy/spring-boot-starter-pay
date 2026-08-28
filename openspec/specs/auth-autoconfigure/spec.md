# auth-autoconfigure Specification

## Purpose
Spring Boot auto-configuration that turns `pay-auth` into a drop-in starter: a secure-by-default path-composable `SecurityFilterChain`, service and controller bean wiring, `pay-mail`-backed auth emails, and the optional `PayUser`→`PayCustomer` bridge.

## Requirements

### Requirement: Drop-in auth starter
Adding `pay-auth-autoconfigure` SHALL provide working form login, OAuth2 login,
registration, verification, password-reset, and change-password endpoints with no
`@Configuration` in the host app beyond `application.yml` OAuth2 client
registrations.

#### Scenario: Fresh app
- **WHEN** an app depends on `pay-auth-autoconfigure` and configures a Google client registration
- **THEN** the context starts with a default `SecurityFilterChain`
- **AND** `/pay/auth/register`, `/pay/auth/verify`, `/pay/auth/password-reset/**`, `/pay/auth/login`, `/pay/auth/logout` are all mapped

### Requirement: Secure-by-default filter chain
The default `SecurityFilterChain` SHALL enable CSRF for all browser flows and
disable it only for `/pay/webhooks/**`; use session-fixation protection; permit
the public auth paths and webhooks; require authentication for everything else;
and present a generic credentials error that does not reveal whether an account
exists.

#### Scenario: CSRF on state-changing endpoint
- **WHEN** a POST to `/pay/auth/change-password` arrives without a CSRF token
- **THEN** the response is `403`

#### Scenario: Webhook bypasses CSRF and auth
- **WHEN** a POST to `/pay/webhooks/stripe` arrives with no session and no CSRF token
- **THEN** it reaches the webhook controller (not blocked by the security chain)

#### Scenario: Host app overrides the chain
- **WHEN** the host app defines its own `SecurityFilterChain` bean
- **THEN** the default chain is not created

### Requirement: Remember-me opt-in (hash-based)
Remember-me SHALL use the hash-based token scheme (no persistent-token table) and
be active only when `spring.security.remember-me.key` is configured. With no key,
only session cookies SHALL be issued.

#### Scenario: No remember-me key
- **WHEN** a user logs in and no remember-me key is set
- **THEN** no `remember-me` cookie is issued and no persistent-token schema is required

#### Scenario: Remember-me key present
- **WHEN** a key is configured and the login form requests it
- **THEN** a hash-based `remember-me` cookie is issued

### Requirement: Both social-login user services wired
The default chain SHALL register both `oidcUserService` (OIDC providers such as
Google) and `userService` (OAuth2 providers such as GitHub) on `oauth2Login`.

#### Scenario: Google via OIDC
- **WHEN** a Google (OIDC) login completes
- **THEN** `PayOidcUserService` runs and a linked `PayUser` exists

#### Scenario: GitHub via OAuth2
- **WHEN** a GitHub login completes
- **THEN** `PayOAuth2UserService` runs, resolves the verified primary email, and a linked `PayUser` exists

### Requirement: Auth mail service wired on top of pay-mail
`pay-auth-autoconfigure` SHALL register `PayAuthMailService` when a
`PayEmailSender` bean is present (supplied by `pay-mail`'s autoconfiguration) and
SHALL NOT redefine the sender or template beans.

#### Scenario: Sender comes from pay-mail
- **WHEN** the context starts with `pay-auth-autoconfigure` on the classpath
- **THEN** exactly one `PayEmailSender` bean exists, contributed by `pay-mail`
- **AND** `PayAuthMailService` uses it to send verification and reset mail

### Requirement: Login-attempt events wired
The autoconfiguration SHALL ensure Spring Security authentication events are
published and that `PayLoginAttemptService` is subscribed, so lockout works with
the default chain.

#### Scenario: Lockout works out of the box
- **WHEN** five bad-credential logins occur against the default chain
- **THEN** the sixth attempt is rejected as locked without any host-app wiring

### Requirement: Optional PayUser → PayCustomer bridge
When a `PaymentProcessor` bean is present, registering a new `PayUser` SHALL
create a `PayCustomer` (`ownerType="PayUser"`) after the registration transaction
commits, using a deterministic idempotency key. A processor failure SHALL be
logged and SHALL NOT fail registration. Removing the payments jars SHALL leave
auth fully functional.

#### Scenario: Bridge active
- **WHEN** both starters are present and a user registers
- **THEN** after commit a `PayCustomer` exists for `("PayUser", userId)`

#### Scenario: Redelivered registration event
- **WHEN** the registration event is processed twice
- **THEN** only one `PayCustomer` is created (idempotency key dedupes)

#### Scenario: Processor down during registration
- **WHEN** the processor throws while the bridge runs
- **THEN** registration still succeeds and the failure is logged

#### Scenario: Payments jars absent
- **WHEN** only `pay-auth-autoconfigure` is on the classpath
- **THEN** the bridge autoconfiguration backs off and all auth flows work

### Requirement: Auth schema shipped in-jar
The `pay-auth-autoconfigure` jar SHALL contain
`db/migration/pay_auth/V1__create_pay_auth_tables.sql` and
`V2__pay_auth_indexes.sql` creating `pay_users` (with lockout, reset, and
verification token columns), `pay_oauth_identities`, `pay_teams`,
`pay_team_memberships`, plus unique nullable indexes on the reset and verification
token columns.

#### Scenario: Migration on empty database
- **WHEN** Flyway runs `db/migration/pay_auth` against an empty PostgreSQL database
- **THEN** all four tables are created
- **AND** `password_reset_token` and `email_verification_token` each have a unique nullable index
- **AND** `pay_oauth_identities` has a unique `(provider, provider_user_id)` index
