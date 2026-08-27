## ADDED Requirements

### Requirement: Stripe Checkout and Portal via the SDK
`StripeProcessor` SHALL implement `createCheckoutSession` via
`com.stripe.model.checkout.Session.create` and `createBillingPortalSession` via
`com.stripe.model.billingportal.Session.create`, passing owner metadata through
`StripeIdMapper` and an idempotency key on checkout creation.

#### Scenario: Checkout session forwards owner metadata and idempotency key
- **WHEN** `createCheckoutSession` is called twice with the same `clientReferenceId`
- **THEN** both calls send the same `Idempotency-Key`
- **AND** the created session metadata encodes the `PayCustomer` owner reference

### Requirement: Checkout webhook types mapped
`StripeEventMapper` SHALL map `checkout.session.completed`,
`checkout.session.async_payment_succeeded`, and
`checkout.session.async_payment_failed`, carrying the session id plus any
resulting subscription / payment-intent / customer ids in `rawData`.

#### Scenario: Completed session carries downstream ids
- **WHEN** a `checkout.session.completed` event for a subscription is mapped
- **THEN** `rawData` includes the checkout session id, the subscription id, and the customer id
