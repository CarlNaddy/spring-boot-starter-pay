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

import dev.payspring.core.event.PayWebhookEvent;

/**
 * Seam the {@link PayWebhookController} uses to time and count webhook
 * processing without a hard dependency on Micrometer. The default is
 * {@link #NOOP}; {@code PayMetricsAutoConfiguration} supplies a Micrometer-backed
 * implementation when {@code io.micrometer} is on the classpath.
 */
public interface PayWebhookObserver {

    /** Does nothing but run the dispatch. */
    PayWebhookObserver NOOP = new PayWebhookObserver() {
        @Override
        public void observe(String processorName, PayWebhookEvent event, Runnable dispatch) {
            dispatch.run();
        }
    };

    /**
     * Run {@code dispatch}, recording a {@code pay.webhooks.received} count (tagged
     * with the event type and processor) and a {@code pay.webhooks.processing.duration}
     * sample around it. Any exception from {@code dispatch} propagates unchanged.
     */
    void observe(String processorName, PayWebhookEvent event, Runnable dispatch);

    /**
     * Record the result of the state-sync step as
     * {@code pay.webhooks.synced{type,processor,outcome}}. No-op by default.
     */
    default void recordSync(String processorName, PayWebhookEvent event, String outcome) {
    }
}
