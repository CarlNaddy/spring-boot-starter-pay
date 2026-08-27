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
package dev.payspring.core.webhook;

/**
 * Makes webhook processing safe to retry. Providers redeliver events on any
 * non-2xx response (and support manual redelivery), so the same event id can
 * arrive many times, possibly days apart.
 *
 * <p>The webhook controller calls {@link #markReceived} on arrival; if it returns
 * {@code false} the event has already been seen and processing is skipped.
 * {@link #markProcessed} is called once the event has been fully handled.</p>
 */
public interface WebhookIdempotencyGuard {

    /**
     * @return {@code true} if this ({@code processor}, {@code eventId}) has
     *         already been marked processed.
     */
    boolean alreadyProcessed(String processor, String eventId);

    /**
     * Atomically claim this event for processing.
     *
     * @return {@code true} if the caller is the first to receive it (proceed to
     *         process), {@code false} if it was already recorded (skip).
     */
    boolean markReceived(String processor, String eventId, String type, String payload);

    /** Mark a previously-received event as fully processed. */
    void markProcessed(String processor, String eventId);
}
