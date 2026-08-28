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
package dev.payspring.autoconfigure.metrics;

import dev.payspring.autoconfigure.web.PayWebhookObserver;
import dev.payspring.core.event.PayWebhookEvent;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.Timer;

/**
 * Micrometer-backed {@link PayWebhookObserver}: a {@code pay.webhooks.received}
 * counter tagged {@code type} and {@code processor}, and a
 * {@code pay.webhooks.processing.duration} timer around the dispatch.
 */
public class PayWebhookMetricsObserver implements PayWebhookObserver {

    private final MeterRegistry registry;

    public PayWebhookMetricsObserver(MeterRegistry registry) {
        this.registry = registry;
    }

    @Override
    public void observe(String processorName, PayWebhookEvent event, Runnable dispatch) {
        registry.counter("pay.webhooks.received",
                "type", event.type().name(),
                "processor", processorName).increment();
        Timer.Sample sample = Timer.start(registry);
        try {
            dispatch.run();
        } finally {
            sample.stop(registry.timer("pay.webhooks.processing.duration", "processor", processorName));
        }
    }

    @Override
    public void recordSync(String processorName, PayWebhookEvent event, String outcome) {
        registry.counter("pay.webhooks.synced",
                "type", event.type().name(),
                "processor", processorName,
                "outcome", outcome).increment();
    }
}
