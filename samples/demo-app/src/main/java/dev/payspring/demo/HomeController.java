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
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;

/**
 * Serves the sample's Thymeleaf pages. The auth POST targets
 * ({@code /pay/auth/register}, {@code /pay/auth/login},
 * {@code /pay/auth/password-reset/*}) belong to {@code pay-auth}; these views just
 * render the forms that drive them.
 */
@Controller
public class HomeController {

    private final DemoBillingService billing;

    public HomeController(DemoBillingService billing) {
        this.billing = billing;
    }

    @GetMapping("/")
    public String home(Principal principal, Model model) {
        model.addAttribute("user", principal != null ? principal.getName() : null);
        return "home";
    }

    @GetMapping("/register")
    public String register() {
        return "register";
    }

    @GetMapping("/login")
    public String login(@RequestParam(required = false) String error, Model model) {
        model.addAttribute("error", error != null);
        return "login";
    }

    @GetMapping("/verify-result")
    public String verifyResult(@RequestParam(required = false) String status, Model model) {
        model.addAttribute("ok", !"error".equals(status));
        return "verify-result";
    }

    @GetMapping("/password-reset")
    public String passwordResetRequest() {
        return "password-reset-request";
    }

    @GetMapping("/password-reset/confirm")
    public String passwordResetConfirm(@RequestParam(required = false) String token, Model model) {
        model.addAttribute("token", token != null ? token : "");
        return "password-reset-confirm";
    }

    @GetMapping("/billing")
    public String billing(Principal principal, Model model) {
        model.addAttribute("subscription", billing.currentSubscription(principal).orElse(null));
        model.addAttribute("priceStandard", DemoBillingService.PRICE_STANDARD);
        model.addAttribute("pricePro", DemoBillingService.PRICE_PRO);
        return "billing";
    }
}
