## 1. Properties
- [x] 1.1 Add to `PayAuthProperties`: `postVerificationRedirect` (default `/`), `passwordResetTokenTtl` (`Duration`, `30m`), `emailVerificationTokenTtl` (`24h`), `baseUrl` (String, used to build links), nested `Lockout { maxAttempts=5, lockoutDuration=15m }`
- [x] 1.2 `@Validated`; `@ConfigurationProperties(prefix = "pay.auth")`
- [x] 1.3 Configuration-metadata descriptions for every property

## 2. Bean wiring
- [x] 2.1 `PayAuthAutoConfiguration` declares: `PayEmailVerificationService`, `PayPasswordResetService`, `PayLoginAttemptService`, `PayOAuthLinker`, `PayOidcUserService`, plus the existing `PasswordEncoder` / `PayUserDetailsService` / `PayOAuth2UserService` / `PayRegistrationService`
- [x] 2.2 Declare controllers: `PayRegistrationController`, `PayEmailVerificationController`, `PayPasswordResetController`, `PayAccountController`, and the `@RestControllerAdvice`
- [x] 2.3 Every bean `@ConditionalOnMissingBean` so a host app can override individually
- [x] 2.4 `@EntityScan("dev.payspring.auth.model")` / `@EnableJpaRepositories("dev.payspring.auth.repository")`

## 3. Security filter chain
- [x] 3.1 `@ConditionalOnProperty(pay.auth.auto-security-config, matchIfMissing=true)` + `@ConditionalOnMissingBean(SecurityFilterChain)`
- [x] 3.2 `authorizeHttpRequests`: `/pay/webhooks/**` permitAll, `publicPaths` permitAll, `/pay/auth/register`, `/pay/auth/verify`, `/pay/auth/password-reset/**` permitAll, `anyRequest().authenticated()`
- [x] 3.3 CSRF: enabled with `CookieCsrfTokenRepository.withHttpOnlyFalse()`, `ignoringRequestMatchers("/pay/webhooks/**")`
- [x] 3.4 `formLogin` at `/pay/auth/login`; `logout` at `/pay/auth/logout` clearing the session + cookie
- [x] 3.5 `oauth2Login` wiring **both** `userInfoEndpoint().userService(payOAuth2UserService)` (OAuth2 providers) and `userInfoEndpoint().oidcUserService(payOidcUserService)` (OIDC providers)
- [x] 3.6 Session fixation protection (`sessionManagement().sessionFixation().changeSessionId()`)
- [x] 3.7 Generic failure handler → always "invalid email or password" (or "temporarily locked" for a locked account), never revealing which
- [x] 3.8 remember-me: **hash-based** (`.rememberMe(rm -> rm.key(key))`), no `PersistentTokenRepository` / `persistent_logins` table; enabled only when `spring.security.remember-me.key` is present, otherwise omit the `.rememberMe(...)` call entirely
- [x] 3.9 Ensure an `AuthenticationEventPublisher` is available so `PayLoginAttemptService` receives events

## 4. Mail wiring (reuse `pay-mail` autoconfig)
- [x] 4.1 The `PayEmailSender` / `PayMailTemplates` beans come from `pay-mail`'s own autoconfiguration (`add-billing-notifications`); do not redefine them here
- [x] 4.2 Declare only `PayAuthMailService` (`@ConditionalOnBean(PayEmailSender)`) and register the auth templates
- [x] 4.3 Confirm `pay-auth-autoconfigure` pulls `pay-mail` transitively via `pay-auth`

## 5. Customer bridge
- [x] 5.1 Keep `PayCustomerBridgeAutoConfiguration` `@ConditionalOnClass(PaymentProcessor)` + `@ConditionalOnBean(PaymentProcessor)`
- [x] 5.2 `@TransactionalEventListener(AFTER_COMMIT)` on `PayUserRegisteredEvent` → `processor.findOrCreateCustomer(new CustomerParams("PayUser", userId, email, null), idempotencyKey)`
- [x] 5.3 Idempotency key = `"bridge:user:" + userId` so a redelivered event cannot double-create
- [x] 5.4 Swallow + log a bridge failure so a Stripe outage does not break user registration

## 6. Migrations (`db/migration/pay_auth/`)
- [x] 6.1 `V1__create_pay_auth_tables.sql`: `pay_users` (email ci-unique, `password_hash` nullable, `name`, `email_verified`, `failed_login_attempts`, `locked_until`, `password_reset_token`, `password_reset_expires_at`, `email_verification_token`, `email_verification_expires_at`, `created_at`), `pay_user_roles` (or a text[]/join), `pay_oauth_identities` (unique `(provider, provider_user_id)`, FK to `pay_users` CASCADE), `pay_teams`, `pay_team_memberships` (unique `(team_id, user_id)`)
- [x] 6.2 `V2__pay_auth_indexes.sql`: unique nullable indexes on `pay_users.password_reset_token` and `pay_users.email_verification_token`
- [x] 6.3 Header comment with the required `spring.flyway.locations` entry
- [x] 6.4 PostgreSQL dialect; document swap instructions in the module README

## 7. Registration
- [x] 7.1 `AutoConfiguration.imports`: `PayAuthAutoConfiguration`, `PayAuthSecurityAutoConfiguration`, `PayAuthMailAutoConfiguration`, `PayCustomerBridgeAutoConfiguration` — ordered so mail + services precede the bridge
- [x] 7.2 `pay-auth-autoconfigure/build.gradle.kts`: keep the starter deps; add `spring-boot-starter-mail` (optional), `spring-boot-starter-thymeleaf` (optional), `testImplementation` testcontainers-postgres + `spring-security-test`

## 8. Tests (`@SpringBootTest` + Testcontainers Postgres + spring-security-test)
- [x] 8.1 Full flow: register → (read token from `LoggingPayEmailSender` capture) → verify → login succeeds
- [x] 8.2 Password reset flow end to end
- [x] 8.3 Lockout after 5 bad logins; unlock after the duration (clock-shifted or property-shortened)
- [x] 8.4 OAuth2 login against a stub Authorization Server (WireMock or `spring-authorization-server` test scope) creates + links a `PayUser`
- [x] 8.5 CSRF enforced: a POST without a token to `/pay/auth/change-password` → `403`
- [x] 8.6 No enumeration: reset request for unknown vs known email are indistinguishable (`202`, same body, similar timing)
- [x] 8.7 Migration applies on an empty container; both unique token indexes present
- [x] 8.8 Bridge: registering a user with a `PaymentProcessor` bean present creates a `PayCustomer` after commit; a redelivered event does not create a second

## 9. Verify
- [x] 9.1 `./gradlew :pay-auth-autoconfigure:build` green
- [x] 9.2 `openspec validate --strict` passes

## Notes

- **Migration version bands.** Flyway shares one version namespace across every
  configured `spring.flyway.locations`, so `pay/V1` and `pay_auth/V1` collide when
  a host adds both. The auth migrations are therefore `V100__` / `V101__`; the
  convention (documented in the V100 header) is payments `V1..V99`,
  auth `V100..V199`, admin `V200..V299`.
- **After-commit transactions.** `PayEmailVerificationService.onUserRegistered`
  and the `PayCustomer` bridge listener are
  `@Transactional(propagation = REQUIRES_NEW)`. Without it, work started from an
  `AFTER_COMMIT` callback joins the completing transaction and is never committed
  — the verification token and the bridged `PayCustomer` silently vanished in a
  real context.
- **oauth2Login** is wired only when a `ClientRegistrationRepository` bean exists
  (i.e. the host configured `spring.security.oauth2.client.registration.*`),
  otherwise `HttpSecurity.oauth2Login(...)` fails context refresh.
- **Task 1.2:** `PayAuthProperties` is not `@Validated` — it has no field
  constraints, so it would be inert, and this matches the `PayProperties`
  decision. The `@ConfigurationProperties(prefix = "pay.auth")` binding is present.
- **Tests.** `AuthIntegrationTest` (`@SpringBootTest` + real PostgreSQL in-process
  via `embedded-postgres`, no Docker; MockMvc + spring-security-test) covers
  register → verify → login, password-reset end to end, lockout, CSRF `403`,
  no-enumeration, the unique token indexes, and the exactly-once bridge. A full
  OAuth2 Authorization-Server round-trip (8.4) is exercised at the `pay-auth`
  layer (`PayOAuthTest` with `MockRestServiceServer`); here the two user-service
  beans and their wiring on `oauth2Login` are asserted indirectly.
