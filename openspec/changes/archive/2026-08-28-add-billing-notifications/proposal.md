## Why
Pay ships `Pay::UserMailer` — receipt, refund, payment-action-required,
subscription-trial-will-end, subscription-renewal — each individually
switchable, with a zero-config dev transport. The current docs only have an
auth-scoped email abstraction inside `pay-auth`. This change extracts a shared
`pay-mail` module and adds the billing emails, driven by the domain events the
payments track already publishes.

## What Changes
- **New `pay-mail` module** (no Spring Boot autoconfigure dependency):
  - `PayEmail(to, subject, textBody, htmlBody?)` record, `PayEmailSender`
    interface.
  - `SmtpPayEmailSender` (`JavaMailSender`, multipart when HTML present).
  - `LoggingPayEmailSender` — real transport-less impl, logs subject + text +
    links at INFO; the zero-config dev default.
  - `PayMailTemplates` — plain-text always, Thymeleaf HTML when a `TemplateEngine`
    is present; template lookup by key under `templates/pay/mail/`.
  - `pay-mail` autoconfiguration: pick `SmtpPayEmailSender` when
    `spring.mail.host` is set, else `LoggingPayEmailSender`;
    `@ConditionalOnMissingBean(PayEmailSender)`.
- **Billing email listeners** in `pay-autoconfigure`:
  - `PayChargeEvent SUCCEEDED` → receipt; `... REFUNDED` → refund notice.
  - `PayInvoiceEvent PAYMENT_FAILED` / charge `REQUIRES_ACTION` →
    payment-action-required (with the hosted link).
  - `PaySubscriptionEvent TRIAL_WILL_END` → trial-ending notice.
  - `PayInvoiceEvent PAID` for a renewal → subscription-renewal receipt.
- **Config** `pay.mail`: `from`, `enabled` (master), and per-type
  `receipt/refund/payment-action-required/trial-will-end/renewal.enabled`.
  Recipient resolution via a `PayBillingRecipientResolver`
  (`PayCustomer` → email; default uses `PayCustomer.email`).
- **Templates** shipped for all five billing emails (text + HTML).
- **`pay-auth` re-based** onto `pay-mail` (its own change already updated to
  consume it).

## Impact
- Affected specs: `billing-notifications` (new)
- Affected code: new `pay-mail/**`, `pay-autoconfigure`
  `PayBillingMailAutoConfiguration` + listeners + `PayMailProperties`, templates
  under `pay-autoconfigure/src/main/resources/templates/pay/mail/`
- `bootstrap-build-toolchain` already registers the `pay-mail` module.
- Consumed by `add-auth`.
