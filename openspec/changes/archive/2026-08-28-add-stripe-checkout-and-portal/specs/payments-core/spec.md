## ADDED Requirements

### Requirement: Hosted Checkout session creation
`PaymentProcessor` SHALL provide `createCheckoutSession(PayCustomer,
CheckoutParams)` returning a `CheckoutSession` with a provider-hosted `url`.
`CheckoutParams` SHALL support `mode` (`PAYMENT`, `SUBSCRIPTION`, `SETUP`), line
items, success/cancel URLs (with configurable fallbacks), trial days, promotion
codes, a client reference id, and metadata. No card data SHALL pass through the
application.

#### Scenario: Subscription checkout
- **WHEN** `createCheckoutSession` is called with `mode=SUBSCRIPTION` and a price line item
- **THEN** a `CheckoutSession` with a non-null hosted `url` is returned

#### Scenario: Missing URLs with no default
- **WHEN** neither `CheckoutParams` nor `pay.checkout.default-*-url` provides success/cancel URLs
- **THEN** the call fails fast with an actionable message

#### Scenario: Setup mode needs no line items
- **WHEN** `mode=SETUP` and `lineItems` is empty
- **THEN** validation passes and a session for saving a card is created

### Requirement: Billing Portal session creation
`PaymentProcessor` SHALL provide `createBillingPortalSession(PayCustomer,
returnUrl)` returning a `BillingPortalSession` with a provider-hosted `url`, using
`pay.checkout.default-portal-return-url` when `returnUrl` is null.

#### Scenario: Portal session
- **WHEN** `createBillingPortalSession` is called for a known customer
- **THEN** a `BillingPortalSession` with a non-null `url` is returned

### Requirement: Checkout completion links results to the local customer
On `checkout.session.completed`, the state synchronizer SHALL attach the created
subscription, charge, and/or payment method to the local `PayCustomer`.

#### Scenario: Subscription checkout completes
- **WHEN** a `SUBSCRIPTION` checkout completes and its webhook is processed
- **THEN** a local `PaySubscription` exists, linked to the initiating `PayCustomer`

#### Scenario: Setup checkout completes
- **WHEN** a `SETUP` checkout completes
- **THEN** a local `PayPaymentMethod` is stored and marked default for the customer
