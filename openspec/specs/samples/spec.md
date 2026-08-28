# samples Specification

## Purpose
A runnable end-to-end sample application that exercises registration, email verification, session login, subscription management, the admin UI, and webhook-driven events using only `dev.payspring.*` types, plus the test that compiles and checks the README code snippets so the docs cannot drift.

## Requirements

### Requirement: Runnable end-to-end sample
`samples/demo-app` SHALL be a runnable Spring Boot application that exercises
registration, email verification, session login, subscription creation, and
webhook-driven event handling using only `dev.payspring.*` types. It SHALL NOT be
published as a library artifact.

#### Scenario: Local boot
- **WHEN** a developer sets the datasource, Google client, and Stripe test env vars and runs the app
- **THEN** it starts on port 8080 with the payments and auth endpoints mapped
- **AND** emails are written to the log via `LoggingPayEmailSender` (no SMTP configured)

#### Scenario: Not on the publish list
- **WHEN** `./gradlew publishToMavenLocal` runs
- **THEN** no artifact is produced for `samples:demo-app`

#### Scenario: Credential-free run
- **WHEN** the app is started with `--spring.profiles.active=demo-fake`
- **THEN** it boots with `pay.default-processor=fake` and the full journey works with no Stripe keys

#### Scenario: Admin UI reachable
- **WHEN** the sample is running and a seeded `ROLE_PAY_ADMIN` user signs in
- **THEN** `/pay/admin` renders the dashboard with the sample's billing data

### Requirement: Full-journey integration test
The sample SHALL contain a `@SpringBootTest(webEnvironment=RANDOM_PORT)` test,
backed by Testcontainers PostgreSQL and a WireMock Stripe stub, covering
register → verify → login → subscribe → simulated webhook → listener fired.

#### Scenario: Journey passes
- **WHEN** the end-to-end test runs
- **THEN** a user is registered and verified using the token captured from the email sender
- **AND** an authenticated session subscribes to a plan
- **AND** posting a signed `customer.subscription.created` fixture to `/pay/webhooks/stripe` causes a `PaySubscriptionEvent` of type `SUBSCRIPTION_CREATED` to be observed by the sample's listener

#### Scenario: Webhook replay is idempotent in the sample
- **WHEN** the same webhook fixture is posted twice
- **THEN** the second response is `409` and the listener fires only once

### Requirement: README code samples are executed
Every module README code sample SHALL be compiled and executed by a test, so
documentation cannot drift from behaviour.

#### Scenario: README snippet drift
- **WHEN** a README `java` sample no longer compiles against the current API
- **THEN** `./gradlew :samples:demo-app:test` fails
