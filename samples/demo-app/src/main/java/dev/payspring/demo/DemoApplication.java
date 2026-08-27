/*
 * Copyright 2026 Carl Naddy
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.payspring.demo;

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
