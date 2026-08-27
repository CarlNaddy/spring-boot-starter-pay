# spring-boot-starter-pay

A Spring Boot equivalent of Ruby on Rails' [Pay](https://github.com/pay-rails/pay) gem:
a processor-agnostic payments layer, plus an optional, separate auth starter with
password login and OAuth2 social sign-in.

Two independent starters, composable but not coupled:

| Module | What it gives you |
|---|---|
| `pay-starter` | `PayCustomer` / `PayCharge` / `PaySubscription` JPA entities, a `PaymentProcessor` interface, a Stripe adapter, a pre-wired `/pay/webhooks/stripe` endpoint, and normalized `ApplicationEvent`s for charge/subscription state changes. |
| `pay-auth-autoconfigure` + `pay-auth` | `PayUser` entity, password registration/login, Google/GitHub OAuth2 login, email verification flow, and (if `pay-starter` is also on the classpath) auto-creation of a `PayCustomer` per new user. |

## Why split payments from auth

Pay and Devise are separate gems in Rails for a reason: plenty of apps already have
their own user model or auth provider and only want the billing piece. Pulling in
`pay-starter` alone gets you payments with zero opinions about how you authenticate
users -- you just supply an `ownerType`/`ownerId` pair (works with UUIDs, longs,
whatever your `User` PK is).

## Module graph

```
pay-core                  <- interfaces + JPA entities, zero Spring Boot dependency
  |
  +-- pay-stripe           <- StripeProcessor implements PaymentProcessor
  |
  +-- pay-autoconfigure    <- @AutoConfiguration, PayProperties, webhook controller
        |
        +-- pay-starter    <- the POM apps actually depend on

pay-auth                   <- PayUser entity, UserDetailsService, OAuth2UserService
  |
  +-- pay-auth-autoconfigure  <- SecurityFilterChain defaults, registration endpoint,
                                 optional bridge bean that creates a PayCustomer
                                 on new-user registration if pay-core is present
```

## Quick start

```kotlin
dependencies {
    implementation("dev.payspring:pay-starter:0.1.0-SNAPSHOT")
    implementation("dev.payspring:pay-auth-autoconfigure:0.1.0-SNAPSHOT") // optional
}
```

```yaml
pay:
  stripe:
    api-key: ${STRIPE_API_KEY}
    webhook-secret: ${STRIPE_WEBHOOK_SECRET}
  auth:
    require-email-verification: true

spring:
  security:
    oauth2:
      client:
        registration:
          google:
            client-id: ${GOOGLE_CLIENT_ID}
            client-secret: ${GOOGLE_CLIENT_SECRET}
```

That's the whole setup. See `samples/demo-app` for a runnable example, including
an `@EventListener` reacting to billing webhooks with no Stripe types in sight.

## Subscribing a customer

```java
@Service
class BillingService {
    private final PaymentProcessor processor; // Spring injects the configured one
    private final PayCustomerRepository customers;

    PaySubscription subscribeUserToPro(User user) {
        PayCustomer customer = customers
            .findByOwnerTypeAndOwnerIdAndProcessor("User", user.getId().toString(), processor.name())
            .orElseGet(() -> processor.createCustomer(
                new CustomerParams("User", user.getId().toString(), user.getEmail(), null)));

        return processor.subscribe(customer,
            new SubscriptionParams("price_pro_monthly"));
    }
}
```

## Reacting to webhooks

Nothing to wire up -- `POST /pay/webhooks/stripe` is registered automatically,
verifies the Stripe signature, and republishes a normalized event:

```java
@EventListener
void onSubscriptionCanceled(PaySubscriptionEvent event) {
    if (event.type() == PayWebhookEvent.Type.SUBSCRIPTION_CANCELED) {
        // downgrade access
    }
}
```

## What's implemented in this MVP

- [x] `PaymentProcessor` interface + `PayCustomer`/`PayCharge`/`PaySubscription` entities
- [x] Stripe adapter: create customer, one-time charge, refund, subscribe, cancel, plan swap
- [x] Signed webhook endpoint, normalized into `PayChargeEvent` / `PaySubscriptionEvent`
- [x] Flyway migrations shipped in-jar, auto-discovered
- [x] Password auth (`PayUser`, `UserDetailsService`, bcrypt, email verification)
- [x] OAuth2 login (any provider Spring Security supports) auto-linked to `PayUser`
- [x] Optional bridge: new user registration auto-creates a `PayCustomer`

## Deliberately out of scope for v0.1 (see roadmap)

- Additional processors (Paddle, Braintree, PayPal)
- Self-hosted OAuth2/OIDC **provider** (issuing tokens for your own API) --
  v0.1 only covers OAuth2 **login** (consuming an external IdP). If you need to
  issue your own tokens, pair this with `spring-boot-starter-oauth2-resource-server`
  or Spring Authorization Server directly for now.
- Admin UI, dunning/retry logic, usage-based billing, invoices/PDF receipts

## Building

```bash
./gradlew build
```

Requires JDK 21 and a Postgres instance for the Flyway migrations to apply
(swap the `db/migration` SQL dialect if you're on a different database).
