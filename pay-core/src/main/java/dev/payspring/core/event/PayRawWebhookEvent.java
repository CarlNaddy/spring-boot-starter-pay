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
package dev.payspring.core.event;

import java.time.Instant;
import org.springframework.context.ApplicationEvent;

/**
 * Published for <em>every</em> received webhook, before any typed event, so
 * applications can react to provider events the library does not normalize.
 * {@link #rawType()} is the provider's own event-type string, e.g.
 * {@code "customer.subscription.updated"}.
 */
public class PayRawWebhookEvent extends ApplicationEvent {

    private final String processor;
    private final String processorEventId;
    private final String rawType;
    private final String payloadJson;
    private final Instant occurredAt;

    public PayRawWebhookEvent(Object source, String processor, String processorEventId,
            String rawType, String payloadJson, Instant occurredAt) {
        super(source);
        this.processor = processor;
        this.processorEventId = processorEventId;
        this.rawType = rawType;
        this.payloadJson = payloadJson;
        this.occurredAt = occurredAt;
    }

    public String processor() {
        return processor;
    }

    public String processorEventId() {
        return processorEventId;
    }

    public String rawType() {
        return rawType;
    }

    public String payloadJson() {
        return payloadJson;
    }

    public Instant occurredAt() {
        return occurredAt;
    }
}
