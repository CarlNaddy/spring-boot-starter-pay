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
import dev.payspring.admin.action.AdminActionService;
import java.security.Principal;
import java.util.UUID;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/**
 * The mutating half of the admin UI: refund, subscription lifecycle, and webhook
 * retry. Every route is POST-only and CSRF-protected (Spring Security default);
 * each delegates to {@link AdminActionService}, which enforces read-only mode and
 * writes the audit row. On success the browser is redirected back to the entity's
 * detail page with a flash message.
 */
@Controller
@RequestMapping("${pay.admin.path:/pay/admin}")
public class AdminActionController {

    private final AdminActionService actions;
    private final PayAdminSettings settings;

    public AdminActionController(AdminActionService actions, PayAdminSettings settings) {
        this.actions = actions;
        this.settings = settings;
    }

    @PostMapping("/charges/{id}/refund")
    public String refund(@PathVariable UUID id, @RequestParam(required = false) Long amount,
            Principal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("flash", actions.refund(id, amount, actor(principal)));
        return redirect("charges/" + id);
    }

    @PostMapping("/subscriptions/{id}/cancel")
    public String cancel(@PathVariable UUID id,
            @RequestParam(defaultValue = "false") boolean atPeriodEnd,
            Principal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("flash", actions.cancelSubscription(id, atPeriodEnd, actor(principal)));
        return redirect("subscriptions/" + id);
    }

    @PostMapping("/subscriptions/{id}/swap")
    public String swap(@PathVariable UUID id, @RequestParam String priceId,
            Principal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("flash", actions.swapPlan(id, priceId, actor(principal)));
        return redirect("subscriptions/" + id);
    }

    @PostMapping("/subscriptions/{id}/resume")
    public String resume(@PathVariable UUID id, Principal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("flash", actions.resume(id, actor(principal)));
        return redirect("subscriptions/" + id);
    }

    @PostMapping("/subscriptions/{id}/pause")
    public String pause(@PathVariable UUID id, Principal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("flash", actions.pause(id, actor(principal)));
        return redirect("subscriptions/" + id);
    }

    @PostMapping("/subscriptions/{id}/unpause")
    public String unpause(@PathVariable UUID id, Principal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("flash", actions.unpause(id, actor(principal)));
        return redirect("subscriptions/" + id);
    }

    @PostMapping("/webhooks/{id}/retry")
    public String retryWebhook(@PathVariable UUID id, Principal principal, RedirectAttributes flash) {
        flash.addFlashAttribute("flash", actions.retryWebhook(id, actor(principal)));
        return redirect("webhooks/" + id);
    }

    private static String actor(Principal principal) {
        return principal != null ? principal.getName() : "unknown";
    }

    /** Absolute redirect back under the configured admin base path. */
    private String redirect(String relativePath) {
        return "redirect:" + settings.path() + "/" + relativePath;
    }
}
