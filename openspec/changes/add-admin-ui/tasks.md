## 1. Modules & build
- [ ] 1.1 `pay-admin/build.gradle.kts`: `api(project(":pay-core"))`, `api("org.springframework:spring-webmvc")`, `api("org.thymeleaf:thymeleaf-spring6")`, `api("org.springframework.security:spring-security-web")`, `implementation("org.springframework.security:spring-security-config")`
- [ ] 1.2 `pay-admin-autoconfigure/build.gradle.kts`: `api(project(":pay-admin"))`, `api(project(":pay-autoconfigure"))`, `api("org.springframework.boot:spring-boot-autoconfigure")`, `api("org.springframework.boot:spring-boot-starter-thymeleaf")`, `annotationProcessor` config processor, `testImplementation` testcontainers + security-test
- [ ] 1.3 Neither module depends on `pay-auth`

## 2. Properties
- [ ] 2.1 `PayAdminProperties` (`pay.admin`): `enabled` (default true), `path` (`/pay/admin`), `requiredAuthority` (`ROLE_PAY_ADMIN`), `readOnly` (false), `pageSize` (25)
- [ ] 2.2 `@Validated`; config-metadata descriptions

## 3. Security
- [ ] 3.1 `PayAdminSecurityAutoConfiguration`: a `SecurityFilterChain` bean with `@Order(Ordered.HIGHEST_PRECEDENCE + 20)` and `http.securityMatcher(adminPath + "/**")`
- [ ] 3.2 `authorizeHttpRequests`: everything under the matcher requires `hasAuthority(requiredAuthority)` (support both `ROLE_` and bare authorities)
- [ ] 3.3 CSRF enabled (cookie repo consistent with the rest of the starter); no CSRF exemptions
- [ ] 3.4 Reuse the app's existing authentication (form login / OAuth2 / whatever) — the admin chain only authorizes, it does not define a login mechanism; unauthenticated → redirect to the app's entry point or `401` for XHR
- [ ] 3.5 `@ConditionalOnProperty(pay.admin.enabled, matchIfMissing=true)` + `@ConditionalOnMissingBean(name="payAdminSecurityFilterChain")`

## 4. Read view services (query only)
- [ ] 4.1 `AdminCustomerViewService`: paged list (filter by owner type/id, email, processor), detail aggregating charges/subscriptions/payment methods/invoices
- [ ] 4.2 `AdminSubscriptionViewService`, `AdminChargeViewService`, `AdminInvoiceViewService`: paged + detail
- [ ] 4.3 `AdminWebhookViewService`: paged webhook log, filter by type/processor/processed state, payload fetch
- [ ] 4.4 `AdminDashboardService`: active-subscription count, `mrrApprox` = Σ over active subscriptions of (`PayPrice.unitAmount` × `quantity`, normalised to monthly from `PayPrice.interval`/`intervalCount`; skip subscriptions whose `priceId` has no `PayPrice` row and surface that count), 30d charge totals by status, unprocessed/failed webhook count
- [ ] 4.5 All queries use Spring Data derived queries or JPQL — no native string concatenation

## 5. Controllers & views
- [ ] 5.1 `AdminController` mapped under `${pay.admin.path}`: `GET /` dashboard, `GET /customers`, `/customers/{id}`, `/subscriptions`, `/subscriptions/{id}`, `/charges`, `/charges/{id}`, `/invoices`, `/invoices/{id}`, `/webhooks`, `/webhooks/{id}`
- [ ] 5.2 Thymeleaf templates under `templates/pay/admin/` + one `static/pay/admin/admin.css` (self-contained, no CDN)
- [ ] 5.3 Layout fragment with nav + the configured base path; pagination fragment; empty-state handling
- [ ] 5.4 A `@ControllerAdvice` (scoped to the admin package) adds common model attributes (base path, read-only flag, actor name)

## 6. Actions
- [ ] 6.1 `AdminActionService` with one method per action; each: check `!readOnly`, resolve the processor via `PaymentProcessorRegistry.forCustomer(...)`, call the SPI, write an audit row, redirect back with a flash message
- [ ] 6.2 `POST /charges/{id}/refund` (amount optional → full) → `processor.refund`
- [ ] 6.3 `POST /subscriptions/{id}/cancel` (`atPeriodEnd` param) → `processor.cancelSubscription`
- [ ] 6.4 `POST /subscriptions/{id}/swap` (`priceId`) → `processor.swapPlan`
- [ ] 6.5 `POST /subscriptions/{id}/resume` / `/pause` / `/unpause`
- [ ] 6.6 `POST /webhooks/{id}/retry` → re-run `PayStateSynchronizer.sync` + `PayEventDispatcher.dispatch` from the stored payload; new audit row; guard against retrying an unknown processor
- [ ] 6.7 All actions POST-only, CSRF-protected, behind a confirm dialog/step
- [ ] 6.8 `pay.admin.read-only=true` → action routes return `403` and buttons are hidden

## 7. Audit
- [ ] 7.1 `PayAdminAuditLog` entity: `id`, `actor` (from `Authentication.getName()`), `action`, `targetType`, `targetId`, `details` (jsonb), `at`
- [ ] 7.2 `db/migration/pay_admin/V1__create_pay_admin_tables.sql` — table + index on `(target_type, target_id)` and `at`
- [ ] 7.3 Header comment with the required `spring.flyway.locations` addition (`classpath:db/migration/pay_admin`)
- [ ] 7.4 Audit list view: `GET /audit` paged, read-only

## 8. Registration
- [ ] 8.1 `PayAdminAutoConfiguration`: view services, action service, controllers, `ViewResolver`/`ITemplateResolver` for the `pay/admin` prefix, static resource handler for `admin.css`
- [ ] 8.2 `AutoConfiguration.imports` lists `PayAdminAutoConfiguration`, `PayAdminSecurityAutoConfiguration`
- [ ] 8.3 `@ConditionalOnClass({ SpringTemplateEngine.class, DispatcherServlet.class })`

## 9. Tests (`@SpringBootTest` + Testcontainers Postgres + spring-security-test)
- [ ] 9.1 Anonymous request to `/pay/admin` → redirect/401; user without the authority → `403`; user with `ROLE_PAY_ADMIN` → `200`
- [ ] 9.2 Customer detail renders nested charges/subscriptions from seeded data
- [ ] 9.3 Refund action calls the (fake) processor, updates the charge, writes an audit row, redirects with a flash
- [ ] 9.4 Cancel/swap/resume/pause actions each audited and reflected
- [ ] 9.5 Webhook retry re-runs sync+dispatch for a stored event; a second retry is still safe
- [ ] 9.6 CSRF: action POST without token → `403`
- [ ] 9.7 `pay.admin.read-only=true` → actions `403`, buttons absent from HTML
- [ ] 9.8 Custom `pay.admin.path=/ops/billing` and `required-authority=billing-admin` honoured
- [ ] 9.9 Admin chain composes with an app `SecurityFilterChain` (non-admin routes unaffected)
- [ ] 9.10 Migration applies on an empty container

## 10. Verify
- [ ] 10.1 `./gradlew :pay-admin:build :pay-admin-autoconfigure:build` green
- [ ] 10.2 Admin UI reachable in the demo app with a seeded `ROLE_PAY_ADMIN` user
- [ ] 10.3 No external asset requests from any admin page (CSP-safe, offline)
- [ ] 10.4 `openspec validate --strict` passes
