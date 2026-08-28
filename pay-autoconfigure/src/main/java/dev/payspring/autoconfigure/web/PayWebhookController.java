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
import dev.payspring.core.exception.PayInvalidWebhookSignatureException;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.sync.PayStateSynchronizer;
import dev.payspring.core.webhook.WebhookIdempotencyGuard;
import java.nio.charset.StandardCharsets;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;

/**
 * The catch-all provider webhook receiver, mounted at
 * {@code POST ${pay.webhook-path}/{processorName}}. The URL's last segment
 * selects the {@link PaymentProcessor} via the {@link PaymentProcessorRegistry},
 * so one endpoint serves every processor.
 *
 * <h2>Status contract</h2>
 * <p>Order: verify → dedupe → <strong>state sync</strong> → dispatch →
 * mark-processed. The {@link PayStateSynchronizer} upserts the local row the
 * event describes <em>before</em> the typed Spring event fires, so domain
 * {@code @EventListener}s see already-updated state.</p>
 *
 * <ul>
 *   <li>{@code 404} — no processor registered under {@code processorName}</li>
 *   <li>{@code 400} — signature verification failed (logged at warn, body not logged)</li>
 *   <li>{@code 409} — this event id was already received (no sync, no dispatch)</li>
 *   <li>{@code 500} — an unexpected failure in the idempotency guard, parsing, or
 *       the state sync (the provider will retry; the event is NOT marked processed)</li>
 *   <li>{@code 200} — success, including a {@code SKIPPED_*} / {@code NOT_FOUND}
 *       sync outcome, and <em>including when a domain {@code @EventListener}
 *       throws</em></li>
 * </ul>
 *
 * <h2>Why a broken listener still returns 200</h2>
 * <p>Providers redeliver on any non-2xx response, indefinitely. If a bug in a
 * host {@code @EventListener} caused a 500, the provider would hammer the endpoint
 * forever and every redelivery would hit the same bug. So a listener exception is
 * logged at error and the event is still marked processed — the provider stops,
 * and the operator fixes the listener and replays from the dashboard if needed.
 * Listener isolation is provided by the {@code ErrorHandler} on the application
 * event multicaster (see {@code PayAutoConfiguration}); failures inside the
 * dispatcher's own work still propagate and produce a 500.</p>
 *
 * <p>This endpoint is called by the provider, not a logged-in user — exclude it
 * from CSRF and authentication in Spring Security ({@code permitAll()}).</p>
 */
@RestController
public class PayWebhookController {

    private static final Logger log = LoggerFactory.getLogger(PayWebhookController.class);

    private final PaymentProcessorRegistry registry;
    private final PayEventDispatcher dispatcher;
    private final WebhookIdempotencyGuard idempotencyGuard;
    private final PayStateSynchronizer synchronizer;
    private final PayWebhookObserver observer;

    public PayWebhookController(PaymentProcessorRegistry registry, PayEventDispatcher dispatcher,
            WebhookIdempotencyGuard idempotencyGuard, PayStateSynchronizer synchronizer,
            PayWebhookObserver observer) {
        this.registry = registry;
        this.dispatcher = dispatcher;
        this.idempotencyGuard = idempotencyGuard;
        this.synchronizer = synchronizer;
        this.observer = observer;
    }

    @PostMapping("${pay.webhook-path:/pay/webhooks}/{processorName}")
    public ResponseEntity<Void> receive(
            @PathVariable String processorName,
            @RequestBody(required = false) byte[] rawBody,
            @RequestHeader(value = "Stripe-Signature", required = false) String stripeSignature,
            @RequestHeader(value = "Pay-Signature", required = false) String genericSignature) {

        PaymentProcessor processor = registry.find(processorName).orElse(null);
        if (processor == null) {
            log.debug("Webhook for unknown processor '{}'", processorName);
            return ResponseEntity.notFound().build();
        }

        String body = rawBody == null ? "" : new String(rawBody, StandardCharsets.UTF_8);
        String signature = stripeSignature != null ? stripeSignature : genericSignature;

        PayWebhookEvent event;
        try {
            event = processor.parseWebhook(body, signature);
        } catch (PayInvalidWebhookSignatureException e) {
            log.warn("Rejected webhook for '{}': signature verification failed", processorName);
            return ResponseEntity.status(HttpStatus.BAD_REQUEST).build();
        } catch (RuntimeException e) {
            log.error("Failed to parse webhook for '{}'", processorName, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }

        String eventId = event.processorEventId();
        try {
            boolean fresh = idempotencyGuard.markReceived(
                    processor.name(), eventId, event.type().name(), body);
            if (!fresh) {
                log.debug("Duplicate webhook {} for '{}' — already received", eventId, processorName);
                return ResponseEntity.status(HttpStatus.CONFLICT).build();
            }

            PayStateSynchronizer.SyncOutcome outcome = synchronizer.sync(event);
            observer.recordSync(processor.name(), event, outcome.name());
            if (outcome != PayStateSynchronizer.SyncOutcome.CREATED
                    && outcome != PayStateSynchronizer.SyncOutcome.UPDATED) {
                log.debug("Webhook {} for '{}' synced with outcome {}", eventId, processorName, outcome);
            }

            observer.observe(processor.name(), event, () -> dispatcher.dispatch(event, body));
            idempotencyGuard.markProcessed(processor.name(), eventId);
            return ResponseEntity.ok().build();
        } catch (RuntimeException e) {
            log.error("Webhook processing failed for '{}' event {} — returning 500 so the provider retries "
                    + "(event left unprocessed)", processorName, eventId, e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR).build();
        }
    }
}
