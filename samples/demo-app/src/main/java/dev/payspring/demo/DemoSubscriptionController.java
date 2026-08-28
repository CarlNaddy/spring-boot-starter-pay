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

import java.security.Principal;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * The direct-SPI billing forms on {@code billing.html}: subscribe to a plan, swap
 * plan, cancel. (The hosted Checkout / Billing Portal buttons are on
 * {@link BillingController}.)
 */
@Controller
public class DemoSubscriptionController {

    private final DemoBillingService billing;

    public DemoSubscriptionController(DemoBillingService billing) {
        this.billing = billing;
    }

    @PostMapping("/billing/subscribe")
    public String subscribe(Principal principal, @RequestParam String priceId) {
        billing.subscribe(principal, priceId);
        return "redirect:/billing";
    }

    @PostMapping("/billing/swap")
    public String swap(Principal principal, @RequestParam String priceId) {
        billing.swapPlan(principal, priceId);
        return "redirect:/billing";
    }

    @PostMapping("/billing/cancel-subscription")
    public String cancel(Principal principal,
            @RequestParam(defaultValue = "true") boolean atPeriodEnd) {
        billing.cancel(principal, atPeriodEnd);
        return "redirect:/billing";
    }
}
