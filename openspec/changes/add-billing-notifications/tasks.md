## 1. pay-mail module
- [ ] 1.1 `pay-mail/build.gradle.kts`: `api("org.slf4j:slf4j-api")`; **`compileOnly`** (not `api`, so nothing is transitive to `pay-auth`) for `org.springframework:spring-context-support`, `org.springframework.boot:spring-boot-autoconfigure` (module's own `@AutoConfiguration` only), `jakarta.mail:jakarta.mail-api`, `org.thymeleaf:thymeleaf`. The host app provides all of these at runtime via its Boot starters.
- [ ] 1.1a Verify with `./gradlew :pay-auth:dependencies` that adding `pay-mail` does **not** put `spring-boot-autoconfigure` on `pay-auth`'s compile classpath
- [ ] 1.2 `PayEmail(String to, String subject, String textBody, String htmlBody)` record (htmlBody nullable)
- [ ] 1.3 `PayEmailSender` interface: `void send(PayEmail email)`
- [ ] 1.4 `SmtpPayEmailSender(JavaMailSender)` — `MimeMessage` multipart when `htmlBody != null`, else `SimpleMailMessage`
- [ ] 1.5 `LoggingPayEmailSender` — INFO log of `to`, `subject`, `textBody`; documented dev-only, real (not mock)
- [ ] 1.6 `PayMailTemplates`: `Rendered render(String key, Map<String,Object> model)` → `{text, html?}`; text via a simple resource + property interpolation, HTML via injected Thymeleaf `TemplateEngine` when available
- [ ] 1.7 `PayMailAutoConfiguration`: `@ConditionalOnMissingBean(PayEmailSender)`; `SmtpPayEmailSender` when `spring.mail.host` set (and `JavaMailSender` bean present), else `LoggingPayEmailSender`; always provide `PayMailTemplates`
- [ ] 1.8 Register in `pay-mail`'s `AutoConfiguration.imports`
- [ ] 1.9 Unit tests: HTML vs text selection, logging sender captures content, template interpolation, missing-template error

## 2. Billing mail properties & recipient
- [ ] 2.1 `PayMailProperties` (`pay.mail`): `from`, `enabled` (default true), nested per-type `{ receipt, refund, paymentActionRequired, trialWillEnd, renewal }` each `{ enabled }` (defaults: receipt on, refund on, paymentActionRequired on, trialWillEnd on, renewal off)
- [ ] 2.2 `PayBillingRecipientResolver` interface: `Optional<String> emailFor(PayCustomer)`; default impl returns `PayCustomer.email`
- [ ] 2.3 Master `enabled=false` suppresses all; a per-type flag suppresses just that type

## 3. Templates (`templates/pay/mail/`)
- [ ] 3.1 `receipt.txt` / `.html` — amount, currency, date, last4, invoice/hosted link
- [ ] 3.2 `refund.txt` / `.html` — refunded amount, original charge
- [ ] 3.3 `payment-action-required.txt` / `.html` — reason + hosted authentication link
- [ ] 3.4 `trial-will-end.txt` / `.html` — trial end date, manage-billing link
- [ ] 3.5 `subscription-renewal.txt` / `.html` — new period, amount
- [ ] 3.6 All templates use business identity from `pay.mail.from` + optional `pay.business-name`

## 4. Listeners (`pay-autoconfigure`)
- [ ] 4.1 `PayBillingMailAutoConfiguration` `@ConditionalOnBean(PayEmailSender)` + `@ConditionalOnProperty(pay.mail.enabled, matchIfMissing=true)`
- [ ] 4.2 `@EventListener PayChargeEvent`: `SUCCEEDED` → receipt (if enabled); `REFUNDED` → refund
- [ ] 4.3 `@EventListener PayCharge REQUIRES_ACTION` / `PayInvoiceEvent PAYMENT_FAILED` → payment-action-required with the hosted link from the charge/invoice
- [ ] 4.4 `@EventListener PaySubscriptionEvent TRIAL_WILL_END` → trial-will-end
- [ ] 4.5 `@EventListener PayInvoiceEvent PAID` where the invoice has a subscription → subscription-renewal (default off)
- [ ] 4.6 Listeners resolve the recipient via `PayBillingRecipientResolver`; if absent, log and skip
- [ ] 4.7 A listener exception is caught + logged (never breaks webhook processing — consistent with the `200`-on-listener-failure rule)

## 5. Rebase pay-auth
- [ ] 5.1 Confirm `add-auth` consumes `pay-mail` (`api(project(":pay-mail"))`) and ships only `verification` / `password-reset` templates
- [ ] 5.2 `pay-auth-autoconfigure` no longer defines a sender bean

## 6. Tests
- [ ] 6.1 `@SpringBootTest`: a `PayChargeEvent` SUCCEEDED triggers exactly one receipt via a capturing `PayEmailSender`
- [ ] 6.2 `pay.mail.receipt.enabled=false` suppresses the receipt but refund still sends
- [ ] 6.3 `pay.mail.enabled=false` suppresses everything
- [ ] 6.4 No SMTP configured → `LoggingPayEmailSender` active, links present in the log
- [ ] 6.5 Host app defining its own `PayEmailSender` → neither built-in is registered
- [ ] 6.6 payment-action-required email contains the hosted authentication URL

## 7. Verify
- [ ] 7.1 `./gradlew :pay-mail:build :pay-autoconfigure:build` green
- [ ] 7.2 `openspec validate --strict` passes
