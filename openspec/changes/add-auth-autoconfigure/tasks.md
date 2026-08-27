## 1. Properties
- [ ] 1.1 Add to `PayAuthProperties`: `postVerificationRedirect` (default `/`), `passwordResetTokenTtl` (`Duration`, `30m`), `emailVerificationTokenTtl` (`24h`), `baseUrl` (String, used to build links), nested `Lockout { maxAttempts=5, lockoutDuration=15m }`
- [ ] 1.2 `@Validated`; `@ConfigurationProperties(prefix = "pay.auth")`
- [ ] 1.3 Configuration-metadata descriptions for every property

## 2. Bean wiring
- [ ] 2.1 `PayAuthAutoConfiguration` declares: `PayEmailVerificationService`, `PayPasswordResetService`, `PayLoginAttemptService`, `PayOAuthLinker`, `PayOidcUserService`, plus the existing `PasswordEncoder` / `PayUserDetailsService` / `PayOAuth2UserService` / `PayRegistrationService`
- [ ] 2.2 Declare controllers: `PayRegistrationController`, `PayEmailVerificationController`, `PayPasswordResetController`, `PayAccountController`, and the `@RestControllerAdvice`
- [ ] 2.3 Every bean `@ConditionalOnMissingBean` so a host app can override individually
- [ ] 2.4 `@EntityScan("dev.payspring.auth.model")` / `@EnableJpaRepositories("dev.payspring.auth.repository")`

## 3. Security filter chain
- [ ] 3.1 `@ConditionalOnProperty(pay.auth.auto-security-config, matchIfMissing=true)` + `@ConditionalOnMissingBean(SecurityFilterChain)`
- [ ] 3.2 `authorizeHttpRequests`: `/pay/webhooks/**` permitAll, `publicPaths` permitAll, `/pay/auth/register`, `/pay/auth/verify`, `/pay/auth/password-reset/**` permitAll, `anyRequest().authenticated()`
- [ ] 3.3 CSRF: enabled with `CookieCsrfTokenRepository.withHttpOnlyFalse()`, `ignoringRequestMatchers("/pay/webhooks/**")`
- [ ] 3.4 `formLogin` at `/pay/auth/login`; `logout` at `/pay/auth/logout` clearing the session + cookie
- [ ] 3.5 `oauth2Login` wiring **both** `userInfoEndpoint().userService(payOAuth2UserService)` (OAuth2 providers) and `userInfoEndpoint().oidcUserService(payOidcUserService)` (OIDC providers)
- [ ] 3.6 Session fixation protection (`sessionManagement().sessionFixation().changeSessionId()`)
- [ ] 3.7 Generic failure handler → always "invalid email or password" (or "temporarily locked" for a locked account), never revealing which
- [ ] 3.8 remember-me: **hash-based** (`.rememberMe(rm -> rm.key(key))`), no `PersistentTokenRepository` / `persistent_logins` table; enabled only when `spring.security.remember-me.key` is present, otherwise omit the `.rememberMe(...)` call entirely
- [ ] 3.9 Ensure an `AuthenticationEventPublisher` is available so `PayLoginAttemptService` receives events

## 4. Mail wiring (reuse `pay-mail` autoconfig)
- [ ] 4.1 The `PayEmailSender` / `PayMailTemplates` beans come from `pay-mail`'s own autoconfiguration (`add-billing-notifications`); do not redefine them here
- [ ] 4.2 Declare only `PayAuthMailService` (`@ConditionalOnBean(PayEmailSender)`) and register the auth templates
- [ ] 4.3 Confirm `pay-auth-autoconfigure` pulls `pay-mail` transitively via `pay-auth`

## 5. Customer bridge
- [ ] 5.1 Keep `PayCustomerBridgeAutoConfiguration` `@ConditionalOnClass(PaymentProcessor)` + `@ConditionalOnBean(PaymentProcessor)`
- [ ] 5.2 `@TransactionalEventListener(AFTER_COMMIT)` on `PayUserRegisteredEvent` → `processor.findOrCreateCustomer(new CustomerParams("PayUser", userId, email, null), idempotencyKey)`
- [ ] 5.3 Idempotency key = `"bridge:user:" + userId` so a redelivered event cannot double-create
- [ ] 5.4 Swallow + log a bridge failure so a Stripe outage does not break user registration

## 6. Migrations (`db/migration/pay_auth/`)
- [ ] 6.1 `V1__create_pay_auth_tables.sql`: `pay_users` (email ci-unique, `password_hash` nullable, `name`, `email_verified`, `failed_login_attempts`, `locked_until`, `password_reset_token`, `password_reset_expires_at`, `email_verification_token`, `email_verification_expires_at`, `created_at`), `pay_user_roles` (or a text[]/join), `pay_oauth_identities` (unique `(provider, provider_user_id)`, FK to `pay_users` CASCADE), `pay_teams`, `pay_team_memberships` (unique `(team_id, user_id)`)
- [ ] 6.2 `V2__pay_auth_indexes.sql`: unique nullable indexes on `pay_users.password_reset_token` and `pay_users.email_verification_token`
- [ ] 6.3 Header comment with the required `spring.flyway.locations` entry
- [ ] 6.4 PostgreSQL dialect; document swap instructions in the module README

## 7. Registration
- [ ] 7.1 `AutoConfiguration.imports`: `PayAuthAutoConfiguration`, `PayAuthSecurityAutoConfiguration`, `PayAuthMailAutoConfiguration`, `PayCustomerBridgeAutoConfiguration` — ordered so mail + services precede the bridge
- [ ] 7.2 `pay-auth-autoconfigure/build.gradle.kts`: keep the starter deps; add `spring-boot-starter-mail` (optional), `spring-boot-starter-thymeleaf` (optional), `testImplementation` testcontainers-postgres + `spring-security-test`

## 8. Tests (`@SpringBootTest` + Testcontainers Postgres + spring-security-test)
- [ ] 8.1 Full flow: register → (read token from `LoggingPayEmailSender` capture) → verify → login succeeds
- [ ] 8.2 Password reset flow end to end
- [ ] 8.3 Lockout after 5 bad logins; unlock after the duration (clock-shifted or property-shortened)
- [ ] 8.4 OAuth2 login against a stub Authorization Server (WireMock or `spring-authorization-server` test scope) creates + links a `PayUser`
- [ ] 8.5 CSRF enforced: a POST without a token to `/pay/auth/change-password` → `403`
- [ ] 8.6 No enumeration: reset request for unknown vs known email are indistinguishable (`202`, same body, similar timing)
- [ ] 8.7 Migration applies on an empty container; both unique token indexes present
- [ ] 8.8 Bridge: registering a user with a `PaymentProcessor` bean present creates a `PayCustomer` after commit; a redelivered event does not create a second

## 9. Verify
- [ ] 9.1 `./gradlew :pay-auth-autoconfigure:build` green
- [ ] 9.2 `openspec validate --strict` passes
