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

import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.processor.fake.FakeWebhooks;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.client.RestClient;

/**
 * Renders the stub pages the {@code FakePaymentProcessor} redirects to when
 * {@code pay.default-processor=fake}, and lets a test click "Complete" to fire a
 * {@code checkout.session.completed} webhook at the app's own endpoint — so the
 * whole subscribe-via-Checkout flow works offline. Active only for the fake
 * processor.
 */
@Controller
@ConditionalOnProperty(prefix = "pay", name = "default-processor", havingValue = "fake")
public class FakeCheckoutController {

    private final RestClient http;

    public FakeCheckoutController(RestClient.Builder builder,
            org.springframework.core.env.Environment environment) {
        this.http = builder.baseUrl("http://localhost:"
                + environment.getProperty("local.server.port", environment.getProperty("server.port", "8080")))
                .build();
    }

    @GetMapping(value = "/pay/fake/checkout/{id}", produces = "text/html")
    @ResponseBody
    public String checkoutPage(@PathVariable String id) {
        return "<h1>Fake Checkout " + id + "</h1>"
                + "<form method=\"post\" action=\"/pay/fake/checkout/" + id + "/complete\">"
                + "<button type=\"submit\">Complete</button></form>";
    }

    @PostMapping("/pay/fake/checkout/{id}/complete")
    public String complete(@PathVariable String id) {
        http.post().uri("/pay/webhooks/fake")
                .body(FakeWebhooks.envelope(PayWebhookEvent.Type.CHECKOUT_COMPLETED, id))
                .retrieve().toBodilessEntity();
        return "redirect:/billing/success";
    }

    @GetMapping(value = "/pay/fake/portal/{id}", produces = "text/html")
    @ResponseBody
    public String portalPage(@PathVariable String id) {
        return "<h1>Fake Billing Portal " + id + "</h1><a href=\"/billing\">Back</a>";
    }
}
