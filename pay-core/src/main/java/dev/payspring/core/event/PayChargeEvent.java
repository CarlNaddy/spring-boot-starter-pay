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

import dev.payspring.core.model.PayCharge;
import org.springframework.context.ApplicationEvent;

/**
 * Published whenever a charge changes state (succeeded, failed, refunded).
 * Listen with a plain {@code @EventListener} or {@code @TransactionalEventListener}
 * in your application code:
 *
 * <pre>{@code
 * @EventListener
 * void onCharge(PayChargeEvent event) {
 *     if (event.type() == PayWebhookEvent.Type.CHARGE_SUCCEEDED) { ... }
 * }
 * }</pre>
 */
public class PayChargeEvent extends ApplicationEvent {

    private final PayCharge charge;
    private final PayWebhookEvent.Type type;

    public PayChargeEvent(Object source, PayCharge charge, PayWebhookEvent.Type type) {
        super(source);
        this.charge = charge;
        this.type = type;
    }

    public PayCharge charge() { return charge; }
    public PayWebhookEvent.Type type() { return type; }
}
