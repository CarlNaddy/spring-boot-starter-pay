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
package dev.payspring.autoconfigure.web;

import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.exception.InvalidWebhookException;
import dev.payspring.core.processor.PaymentProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * Default catch-all webhook receiver. Auto-registered when a
 * {@link PaymentProcessor} bean is present and {@code pay.auto-webhook-endpoint}
 * is not disabled. Signature verification happens inside
 * {@link PaymentProcessor#parseWebhook}, so this controller never trusts the
 * body until the processor has validated it.
 *
 * <p><b>Important:</b> this endpoint must be excluded from CSRF protection and
 * from any authentication filter chain in Spring Security, since it's called
 * by the payment provider, not a logged-in user. See the sample app's
 * SecurityConfig for the {@code permitAll()} + CSRF-ignore pattern.</p>
 */
@RestController
public class PayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(PayWebhookController.class);

    private final PaymentProcessor processor;
    private final PayEventDispatcher dispatcher;
    private final String basePath;

    public PayWebhookController(PaymentProcessor processor, PayEventDispatcher dispatcher, String basePath) {
        this.processor = processor;
        this.dispatcher = dispatcher;
        this.basePath = basePath;
    }

    @PostMapping("${pay.webhook-path:/pay/webhooks}/{processorName}")
    public ResponseEntity<Void> receive(@PathVariable String processorName,
                                          @RequestBody String rawBody,
                                          @RequestHeader(value = "Stripe-Signature", required = false) String stripeSignature,
                                          @RequestHeader(value = "X-Signature", required = false) String genericSignature) {
        if (!processor.name().equalsIgnoreCase(processorName)) {
            return ResponseEntity.notFound().build();
        }

        String signature = stripeSignature != null ? stripeSignature : genericSignature;

        try {
            PayWebhookEvent event = processor.parseWebhook(rawBody, signature);
            dispatcher.dispatch(event);
            return ResponseEntity.ok().build();
        } catch (InvalidWebhookException e) {
            log.warn("Rejected invalid webhook from {}: {}", processorName, e.getMessage());
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        }
    }
}
