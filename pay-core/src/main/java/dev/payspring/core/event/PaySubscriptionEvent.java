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

import dev.payspring.core.model.PaySubscription;
import org.springframework.context.ApplicationEvent;

/** Published on subscription created/updated/canceled/trial-will-end. */
public class PaySubscriptionEvent extends ApplicationEvent {

    private final PaySubscription subscription;
    private final PayWebhookEvent.Type type;

    public PaySubscriptionEvent(Object source, PaySubscription subscription, PayWebhookEvent.Type type) {
        super(source);
        this.subscription = subscription;
        this.type = type;
    }

    public PaySubscription subscription() { return subscription; }
    public PayWebhookEvent.Type type() { return type; }
}
