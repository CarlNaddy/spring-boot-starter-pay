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
package dev.payspring.admin.web;

import dev.payspring.admin.PayAdminSettings;
import dev.payspring.admin.audit.AdminAuditService;
import dev.payspring.admin.dashboard.AdminDashboardService;
import dev.payspring.admin.view.AdminChargeViewService;
import dev.payspring.admin.view.AdminCustomerViewService;
import dev.payspring.admin.view.AdminInvoiceViewService;
import dev.payspring.admin.view.AdminSubscriptionViewService;
import dev.payspring.admin.view.AdminWebhookViewService;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.server.ResponseStatusException;

/**
 * Every server-rendered read view of the admin UI, mounted under
 * {@code ${pay.admin.path}} (default {@code /pay/admin}). Query-only — all
 * mutations are on {@link AdminActionController}.
 */
@Controller
@RequestMapping("${pay.admin.path:/pay/admin}")
public class AdminController {

    private final PayAdminSettings settings;
    private final AdminDashboardService dashboard;
    private final AdminCustomerViewService customers;
    private final AdminSubscriptionViewService subscriptions;
    private final AdminChargeViewService charges;
    private final AdminInvoiceViewService invoices;
    private final AdminWebhookViewService webhooks;
    private final AdminAuditService audit;

    public AdminController(PayAdminSettings settings, AdminDashboardService dashboard,
            AdminCustomerViewService customers, AdminSubscriptionViewService subscriptions,
            AdminChargeViewService charges, AdminInvoiceViewService invoices,
            AdminWebhookViewService webhooks, AdminAuditService audit) {
        this.settings = settings;
        this.dashboard = dashboard;
        this.customers = customers;
        this.subscriptions = subscriptions;
        this.charges = charges;
        this.invoices = invoices;
        this.webhooks = webhooks;
        this.audit = audit;
    }

    private int size() {
        return settings.pageSize();
    }

    @GetMapping
    public String dashboard(Model model) {
        model.addAttribute("view", dashboard.build());
        return "pay/admin/dashboard";
    }

    // --- customers -----------------------------------------------------

    @GetMapping("/customers")
    public String customers(@RequestParam(required = false) String email,
            @RequestParam(required = false) String processor,
            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", customers.list(email, processor, page, size()));
        model.addAttribute("email", email);
        model.addAttribute("processor", processor);
        return "pay/admin/customers";
    }

    @GetMapping("/customers/{id}")
    public String customer(@PathVariable UUID id, Model model) {
        model.addAttribute("detail", customers.detail(id)
                .orElseThrow(() -> notFound("customer", id)));
        return "pay/admin/customer-detail";
    }

    // --- subscriptions ----------------------------------------------

    @GetMapping("/subscriptions")
    public String subscriptions(@RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", subscriptions.list(status, page, size()));
        model.addAttribute("status", status);
        return "pay/admin/subscriptions";
    }

    @GetMapping("/subscriptions/{id}")
    public String subscription(@PathVariable UUID id, Model model) {
        model.addAttribute("subscription", subscriptions.detail(id)
                .orElseThrow(() -> notFound("subscription", id)));
        return "pay/admin/subscription-detail";
    }

    // --- charges ---------------------------------------------------

    @GetMapping("/charges")
    public String charges(@RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", charges.list(status, page, size()));
        model.addAttribute("status", status);
        return "pay/admin/charges";
    }

    @GetMapping("/charges/{id}")
    public String charge(@PathVariable UUID id, Model model) {
        model.addAttribute("charge", charges.detail(id)
                .orElseThrow(() -> notFound("charge", id)));
        return "pay/admin/charge-detail";
    }

    // --- invoices ------------------------------------------------

    @GetMapping("/invoices")
    public String invoices(@RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", invoices.list(status, page, size()));
        model.addAttribute("status", status);
        return "pay/admin/invoices";
    }

    @GetMapping("/invoices/{id}")
    public String invoice(@PathVariable UUID id, Model model) {
        model.addAttribute("invoice", invoices.detail(id)
                .orElseThrow(() -> notFound("invoice", id)));
        return "pay/admin/invoice-detail";
    }

    // --- webhooks ----------------------------------------------

    @GetMapping("/webhooks")
    public String webhooks(@RequestParam(required = false) String type,
            @RequestParam(required = false) Boolean unprocessed,
            @RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", webhooks.list(type, unprocessed, page, size()));
        model.addAttribute("type", type);
        model.addAttribute("unprocessed", unprocessed);
        return "pay/admin/webhooks";
    }

    @GetMapping("/webhooks/{id}")
    public String webhook(@PathVariable UUID id, Model model) {
        model.addAttribute("event", webhooks.detail(id)
                .orElseThrow(() -> notFound("webhook", id)));
        return "pay/admin/webhook-detail";
    }

    // --- audit -----------------------------------------------

    @GetMapping("/audit")
    public String audit(@RequestParam(defaultValue = "0") int page, Model model) {
        model.addAttribute("page", audit.list(page, size()));
        return "pay/admin/audit";
    }

    private static ResponseStatusException notFound(String what, UUID id) {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "No such " + what + ": " + id);
    }
}
