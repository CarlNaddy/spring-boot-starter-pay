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

import dev.payspring.core.model.BillingPortalSession;
import dev.payspring.core.model.CheckoutParams;
import dev.payspring.core.model.CheckoutSession;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import java.security.Principal;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * The entire "take a payment" surface an app needs: a Checkout button and a
 * Billing-Portal link. Neither renders any card UI — the customer is redirected
 * to Stripe (or, with {@code pay.default-processor=fake}, to a stub page).
 */
@Controller
public class BillingController {

    private final PaymentProcessorRegistry processors;
    private final String priceId;
    private final String baseUrl;

    public BillingController(PaymentProcessorRegistry processors,
            @Value("${demo.price-id:price_demo}") String priceId,
            @Value("${demo.base-url:http://localhost:8080}") String baseUrl) {
        this.processors = processors;
        this.priceId = priceId;
        this.baseUrl = baseUrl;
    }

    @PostMapping("/billing/checkout")
    public String subscribeWithCheckout(Principal principal) {
        PayCustomer customer = customerFor(principal);
        CheckoutSession session = processors.forCustomer(customer).createCheckoutSession(customer,
                new CheckoutParams(dev.payspring.core.model.CheckoutMode.SUBSCRIPTION,
                        java.util.List.of(dev.payspring.core.model.CheckoutLineItem.of(priceId)),
                        baseUrl + "/billing/success", baseUrl + "/billing/cancel",
                        null, true, "demo-" + username(principal), java.util.Map.of()));
        return "redirect:" + session.url();
    }

    @PostMapping("/billing/portal")
    public String manageBilling(Principal principal) {
        PayCustomer customer = customerFor(principal);
        BillingPortalSession session = processors.forCustomer(customer)
                .createBillingPortalSession(customer, baseUrl + "/billing");
        return "redirect:" + session.url();
    }

    @GetMapping("/billing/success")
    @ResponseBody
    public String success() {
        return "Checkout complete — the webhook will sync your subscription shortly.";
    }

    @GetMapping("/billing/cancel")
    @ResponseBody
    public String cancel() {
        return "Checkout cancelled.";
    }

    private PayCustomer customerFor(Principal principal) {
        PaymentProcessor processor = processors.getDefault();
        return processor.findOrCreateCustomer(
                new CustomerParams("DemoUser", username(principal), username(principal) + "@example.com", null));
    }

    private static String username(Principal principal) {
        return principal != null ? principal.getName() : "anonymous";
    }
}
