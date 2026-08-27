package io.paystarter.demo;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * Minimal proof that both starters wire up with nothing but application.yml.
 *
 * What you get for free just by having pay-starter + pay-auth-autoconfigure
 * on the classpath:
 *   - POST/GET endpoints for registration & login (pay-auth)
 *   - Google OAuth2 login, auto-linked to a PayUser (pay-auth)
 *   - A PayCustomer auto-created on registration (pay-auth <-> pay-core bridge)
 *   - Stripe-backed subscribe/charge/cancel via PaymentProcessor (pay-stripe)
 *   - POST /pay/webhooks/stripe wired, verified, and normalized into
 *     ApplicationEvents your code can @EventListener (pay-autoconfigure)
 */
@SpringBootApplication
public class DemoApplication {
    public static void main(String[] args) {
        SpringApplication.run(DemoApplication.class, args);
    }
}
