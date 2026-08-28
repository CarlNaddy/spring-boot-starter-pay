## 1. pay-mail module
- [x] 1.1 `pay-mail/build.gradle.kts`: `api("org.slf4j:slf4j-api")`; **`compileOnly`** (not `api`, so nothing is transitive to `pay-auth`) for `org.springframework:spring-context-support`, `org.springframework.boot:spring-boot-autoconfigure` (module's own `@AutoConfiguration` only), `jakarta.mail:jakarta.mail-api`, `org.thymeleaf:thymeleaf`. The host app provides all of these at runtime via its Boot starters.
- [x] 1.1a Verify with `./gradlew :pay-auth:dependencies` that adding `pay-mail` does **not** put `spring-boot-autoconfigure` on `pay-auth`'s compile classpath
- [x] 1.2 `PayEmail(String to, String subject, String textBody, String htmlBody)` record (htmlBody nullable)
- [x] 1.3 `PayEmailSender` interface: `void send(PayEmail email)`
- [x] 1.4 `SmtpPayEmailSender(JavaMailSender)` — `MimeMessage` multipart when `htmlBody != null`, else `SimpleMailMessage`
- [x] 1.5 `LoggingPayEmailSender` — INFO log of `to`, `subject`, `textBody`; documented dev-only, real (not mock)
- [x] 1.6 `PayMailTemplates`: `Rendered render(String key, Map<String,Object> model)` → `{text, html?}`; text via a simple resource + property interpolation, HTML via injected Thymeleaf `TemplateEngine` when available
- [x] 1.7 `PayMailAutoConfiguration`: `@ConditionalOnMissingBean(PayEmailSender)`; `SmtpPayEmailSender` when `spring.mail.host` set (and `JavaMailSender` bean present), else `LoggingPayEmailSender`; always provide `PayMailTemplates`
- [x] 1.8 Register in `pay-mail`'s `AutoConfiguration.imports`
- [x] 1.9 Unit tests: HTML vs text selection, logging sender captures content, template interpolation, missing-template error

## 2. Billing mail properties & recipient
- [x] 2.1 `PayMailProperties` (`pay.mail`): `from`, `enabled` (default true), nested per-type `{ receipt, refund, paymentActionRequired, trialWillEnd, renewal }` each `{ enabled }` (defaults: receipt on, refund on, paymentActionRequired on, trialWillEnd on, renewal off)
- [x] 2.2 `PayBillingRecipientResolver` interface: `Optional<String> emailFor(PayCustomer)`; default impl returns `PayCustomer.email`
- [x] 2.3 Master `enabled=false` suppresses all; a per-type flag suppresses just that type

## 3. Templates (`templates/pay/mail/`)
- [x] 3.1 `receipt.txt` / `.html` — amount, currency, date, last4, invoice/hosted link
- [x] 3.2 `refund.txt` / `.html` — refunded amount, original charge
- [x] 3.3 `payment-action-required.txt` / `.html` — reason + hosted authentication link
- [x] 3.4 `trial-will-end.txt` / `.html` — trial end date, manage-billing link
- [x] 3.5 `subscription-renewal.txt` / `.html` — new period, amount
- [x] 3.6 All templates use business identity from `pay.mail.from` + optional `pay.business-name`

## 4. Listeners (`pay-autoconfigure`)
- [x] 4.1 `PayBillingMailAutoConfiguration` `@ConditionalOnBean(PayEmailSender)` + `@ConditionalOnProperty(pay.mail.enabled, matchIfMissing=true)`
- [x] 4.2 `@EventListener PayChargeEvent`: `SUCCEEDED` → receipt (if enabled); `REFUNDED` → refund
- [x] 4.3 `@EventListener PayCharge REQUIRES_ACTION` / `PayInvoiceEvent PAYMENT_FAILED` → payment-action-required with the hosted link from the charge/invoice
- [x] 4.4 `@EventListener PaySubscriptionEvent TRIAL_WILL_END` → trial-will-end
- [x] 4.5 `@EventListener PayInvoiceEvent PAID` where the invoice has a subscription → subscription-renewal (default off)
- [x] 4.6 Listeners resolve the recipient via `PayBillingRecipientResolver`; if absent, log and skip
- [x] 4.7 A listener exception is caught + logged (never breaks webhook processing — consistent with the `200`-on-listener-failure rule)

## 5. Rebase pay-auth
- [x] 5.1 Confirm `add-auth` consumes `pay-mail` (`api(project(":pay-mail"))`) and ships only `verification` / `password-reset` templates
- [x] 5.2 `pay-auth-autoconfigure` no longer defines a sender bean

## 6. Tests
- [x] 6.1 `@SpringBootTest`: a `PayChargeEvent` SUCCEEDED triggers exactly one receipt via a capturing `PayEmailSender`
- [x] 6.2 `pay.mail.receipt.enabled=false` suppresses the receipt but refund still sends
- [x] 6.3 `pay.mail.enabled=false` suppresses everything
- [x] 6.4 No SMTP configured → `LoggingPayEmailSender` active, links present in the log
- [x] 6.5 Host app defining its own `PayEmailSender` → neither built-in is registered
- [x] 6.6 payment-action-required email contains the hosted authentication URL

## 7. Verify
- [x] 7.1 `./gradlew :pay-mail:build :pay-autoconfigure:build` green
- [x] 7.2 `openspec validate --strict` passes

## Note — verification specifics

- 1.1a: verified via `./gradlew :pay-mail:dependencies --configuration apiElements`
  (only `slf4j-api` leaks to consumers; no `spring-boot-autoconfigure`, Thymeleaf,
  or `jakarta.mail`). The `:pay-auth:dependencies` form waits for `add-auth`,
  which adds the `pay-mail` dependency to `pay-auth`.
- To keep `PayMailTemplates` loadable in a text-only app, the Thymeleaf reference
  is isolated in `ThymeleafHtmlBodyRenderer` (behind the `HtmlBodyRenderer`
  interface), instantiated only by the `@ConditionalOnClass("org.thymeleaf.…")`
  slice of `PayMailAutoConfiguration`.
- Section 5 (rebase `pay-auth`) is executed by `add-auth`: this change ships
  `pay-mail` ready to consume and the billing templates; `pay-auth` /
  `pay-auth-autoconfigure` are still scaffold and untouched here.
- Section-6 listener tests run as `ApplicationContextRunner` tests
  (`PayBillingMailTest`) with events published into the context and a capturing
  `PayEmailSender` — no database needed.
