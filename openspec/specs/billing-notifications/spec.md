# billing-notifications Specification

## Purpose
Individually toggleable transactional billing emails (receipt, refund, payment-action-required, subscription-trial-will-end, subscription-renewal) driven by domain-event listeners in `pay-autoconfigure` and delivered through the shared `pay-mail` module.

## Requirements

### Requirement: Shared email abstraction with a zero-config dev default
The `pay-mail` module SHALL provide `PayEmailSender` with `SmtpPayEmailSender`
(active when `spring.mail.host` is configured) and `LoggingPayEmailSender`
(active otherwise). `LoggingPayEmailSender` SHALL be a real transport-less
implementation that logs subject, body, and links at INFO. A host-defined
`PayEmailSender` bean SHALL suppress both. `pay-mail` SHALL NOT place a Spring
Boot dependency on its consumers' compile classpath (its `@AutoConfiguration`
uses `compileOnly` `spring-boot-autoconfigure`).

#### Scenario: pay-auth stays Boot-autoconfigure-free
- **WHEN** `pay-auth` (which depends on `pay-mail`) resolves its compile classpath
- **THEN** `org.springframework.boot:spring-boot-autoconfigure` is not present on it

#### Scenario: No SMTP configured
- **WHEN** the app sets no `spring.mail.host`
- **THEN** the active sender is `LoggingPayEmailSender`
- **AND** every "sent" email's body and links appear in the log at INFO

#### Scenario: SMTP configured
- **WHEN** `spring.mail.host` and a `JavaMailSender` are present
- **THEN** the active sender is `SmtpPayEmailSender` and sends multipart when HTML is present

#### Scenario: Host override
- **WHEN** the app declares its own `PayEmailSender` bean
- **THEN** neither `pay-mail` sender is registered

### Requirement: Templated rendering, text always, HTML when available
`PayMailTemplates` SHALL render a plain-text body for every template and an HTML
body only when a Thymeleaf `TemplateEngine` is on the classpath. A missing
template key SHALL raise a clear error at send time.

#### Scenario: HTML engine absent
- **WHEN** Thymeleaf is not on the classpath and a receipt is rendered
- **THEN** `PayEmail.htmlBody` is null and `textBody` is populated

### Requirement: Billing emails driven by domain events
The system SHALL send, via `pay-mail`, a receipt on charge success, a refund
notice on charge refund, a payment-action-required email on
`REQUIRES_ACTION` / invoice payment failure (including the hosted authentication
link), a trial-will-end notice on the matching subscription event, and a
subscription-renewal receipt on renewal invoice payment.

#### Scenario: Receipt on success
- **WHEN** a `PayChargeEvent` of type `SUCCEEDED` is published
- **THEN** exactly one receipt email is sent to the customer's billing address

#### Scenario: Payment action required carries the link
- **WHEN** a charge is `REQUIRES_ACTION`
- **THEN** the email body contains the hosted authentication URL

### Requirement: Per-type and master opt-out
`pay.mail.enabled=false` SHALL suppress all billing emails. Each type SHALL have
its own `pay.mail.<type>.enabled` flag. Defaults: receipt, refund,
payment-action-required, and trial-will-end on; subscription-renewal off.

#### Scenario: Disable just receipts
- **WHEN** `pay.mail.receipt.enabled=false`
- **THEN** charge-success sends no email
- **AND** a refund still sends its notice

#### Scenario: Kill switch
- **WHEN** `pay.mail.enabled=false`
- **THEN** no billing email of any type is sent

### Requirement: Recipient resolution is overridable
Billing emails SHALL address the result of `PayBillingRecipientResolver`, whose
default implementation returns `PayCustomer.email`. When it yields nothing, the
email SHALL be skipped with a log line, not an error.

#### Scenario: Custom resolver
- **WHEN** the host app supplies a `PayBillingRecipientResolver` that maps a team customer to its billing contact
- **THEN** receipts for that customer go to the resolved address

### Requirement: A failing mail listener never breaks webhook processing
An exception thrown while sending a billing email SHALL be caught and logged and
SHALL NOT affect the webhook HTTP response.

#### Scenario: SMTP outage during a webhook
- **WHEN** the SMTP server is unreachable while processing `payment_intent.succeeded`
- **THEN** the webhook still returns `200` and the send failure is logged
