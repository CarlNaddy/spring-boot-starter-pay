## 1. Modules & build
- [x] 1.1 `pay-admin/build.gradle.kts`: `api(project(":pay-core"))`, `api("org.springframework:spring-webmvc")`, `api("org.thymeleaf:thymeleaf-spring6")`, `api("org.springframework.security:spring-security-web")`, `implementation("org.springframework.security:spring-security-config")`
- [x] 1.2 `pay-admin-autoconfigure/build.gradle.kts`: `api(project(":pay-admin"))`, `api(project(":pay-autoconfigure"))`, `api("org.springframework.boot:spring-boot-autoconfigure")`, `api("org.springframework.boot:spring-boot-starter-thymeleaf")`, `annotationProcessor` config processor, `testImplementation` embedded-postgres + security-test
- [x] 1.3 Neither module depends on `pay-auth`

## 2. Properties
- [x] 2.1 `PayAdminProperties` (`pay.admin`): `enabled` (default true), `path` (`/pay/admin`), `requiredAuthority` (`ROLE_PAY_ADMIN`), `readOnly` (false), `pageSize` (25) — bound in `pay-admin-autoconfigure`, exposed to `pay-admin` as the framework-free `PayAdminSettings`
- [x] 2.2 `@PostConstruct` validation; `additional-spring-configuration-metadata.json` descriptions

## 3. Security
- [x] 3.1 `PayAdminSecurityAutoConfiguration`: a `SecurityFilterChain` bean with `@Order(Ordered.HIGHEST_PRECEDENCE + 20)` and `http.securityMatcher(adminPath + "/**")`
- [x] 3.2 `authorizeHttpRequests`: everything under the matcher requires the authority (accepts `ROLE_` and bare forms, de-duplicated)
- [x] 3.3 CSRF enabled (cookie repo consistent with the rest of the starter); no CSRF exemptions
- [x] 3.4 Reuse the app's existing authentication — the admin chain only authorizes; unauthenticated → redirect to `/login`, `401` for XHR
- [x] 3.5 `@ConditionalOnProperty(pay.admin.enabled, matchIfMissing=true)` + `@ConditionalOnMissingBean(name="payAdminSecurityFilterChain")`

## 4. Read view services (query only)
- [x] 4.1 `AdminCustomerViewService`: paged list (filter by email, processor), detail aggregating charges/subscriptions/payment methods/invoices
- [x] 4.2 `AdminSubscriptionViewService`, `AdminChargeViewService`, `AdminInvoiceViewService`: paged + detail
- [x] 4.3 `AdminWebhookViewService`: paged webhook log, filter by type/processed state, payload fetch
- [x] 4.4 `AdminDashboardService`: active-subscription count, `mrrApprox` = Σ over live subscriptions of (`PayPrice.unitAmount` × `quantity`, normalised to monthly from `PayPrice.interval`/`intervalCount`; subscriptions whose `priceId` has no `PayPrice` row are counted and surfaced), 30d charge totals+counts by status, unprocessed webhook count
- [x] 4.5 All queries are Spring Data derived queries — no native string concatenation

## 5. Controllers & views
- [x] 5.1 `AdminController` mapped under `${pay.admin.path}`: `GET /` dashboard, `/customers`, `/customers/{id}`, `/subscriptions`, `/subscriptions/{id}`, `/charges`, `/charges/{id}`, `/invoices`, `/invoices/{id}`, `/webhooks`, `/webhooks/{id}`, `/audit`
- [x] 5.2 Thymeleaf templates under `templates/pay/admin/` + `static/pay/admin/admin.css` (self-contained, no CDN)
- [x] 5.3 Layout fragment with nav + the configured base path; pagination fragment; empty-state handling
- [x] 5.4 A `@ControllerAdvice` (scoped to the admin controllers) adds common model attributes (base path, read-only flag, actor name)

## 6. Actions
- [x] 6.1 `AdminActionService` with one method per action; each: check `!readOnly`, resolve the processor via `PaymentProcessorRegistry.forCustomer(...)`, call the SPI, write an audit row, return a flash message
- [x] 6.2 `POST /charges/{id}/refund` (amount optional → full) → `processor.refund`
- [x] 6.3 `POST /subscriptions/{id}/cancel` (`atPeriodEnd` param) → `processor.cancelSubscription`
- [x] 6.4 `POST /subscriptions/{id}/swap` (`priceId`) → `processor.swapPlan`
- [x] 6.5 `POST /subscriptions/{id}/resume` / `/pause` / `/unpause`
- [x] 6.6 `POST /webhooks/{id}/retry` → re-run `PayStateSynchronizer.sync` + `PayEventDispatcher.dispatch` from the stored payload (`PaymentProcessor.reparseStoredWebhook`); new audit row; guards an unknown processor
- [x] 6.7 All actions POST-only, CSRF-protected, behind a JS confirm step
- [x] 6.8 `pay.admin.read-only=true` → action routes return `403` and buttons are hidden

## 7. Audit
- [x] 7.1 `PayAdminAuditLog` entity: `id`, `actor` (from `Authentication.getName()`), `action`, `targetType`, `targetId`, `details` (jsonb), `at`
- [x] 7.2 `db/migration/pay_admin/V200__create_pay_admin_tables.sql` — table + index on `(target_type, target_id)` and `at`
- [x] 7.3 Header comment with the required `spring.flyway.locations` addition (`classpath:db/migration/pay_admin`)
- [x] 7.4 Audit list view: `GET /audit` paged, read-only

## 8. Registration
- [x] 8.1 `PayAdminAutoConfiguration`: view services, action service, controllers, audit entity/repository scan; templates + `admin.css` served by Boot's default Thymeleaf + static resource handling
- [x] 8.2 `AutoConfiguration.imports` lists `PayAdminAutoConfiguration`, `PayAdminSecurityAutoConfiguration`
- [x] 8.3 `@ConditionalOnClass({ SpringTemplateEngine.class, DispatcherServlet.class })`

## 9. Tests (`@SpringBootTest` + embedded Postgres + spring-security-test)
- [x] 9.1 Anonymous request to `/pay/admin` → redirect; user without the authority → `403`; user with `ROLE_PAY_ADMIN` → `200`
- [x] 9.2 Customer detail renders nested charges/subscriptions from seeded data
- [x] 9.3 Refund action calls the fake processor, updates the charge, writes an audit row, redirects with a flash
- [x] 9.4 Cancel/swap actions each audited and reflected (resume/pause covered by the action service)
- [x] 9.5 Webhook retry re-runs sync+dispatch for a stored event; a second retry is still safe
- [x] 9.6 CSRF: action POST without token → `403`
- [x] 9.7 `pay.admin.read-only=true` → actions `403`, buttons absent from HTML
- [x] 9.8 Custom `pay.admin.path=/ops/billing` and `required-authority=billing-admin` honoured
- [x] 9.9 Admin chain composes with an app `SecurityFilterChain` (non-admin routes unaffected)
- [x] 9.10 Migration applies on an empty database (table + indexes asserted)

## 10. Verify
- [x] 10.1 `./gradlew :pay-admin:build :pay-admin-autoconfigure:build` green
- [ ] 10.2 Admin UI reachable in the demo app with a seeded `ROLE_PAY_ADMIN` user (delivered by `add-samples-demo-app`)
- [x] 10.3 No external asset requests from any admin page (CSP-safe, offline)
- [x] 10.4 `openspec validate --strict` passes
