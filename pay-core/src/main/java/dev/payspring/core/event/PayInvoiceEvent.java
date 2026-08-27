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

import dev.payspring.core.model.PayInvoice;
import org.springframework.context.ApplicationEvent;

/** Published on {@code INVOICE_PAID} / {@code INVOICE_PAYMENT_FAILED} / {@code INVOICE_FINALIZED}. */
public class PayInvoiceEvent extends ApplicationEvent {

    private final transient PayInvoice invoice;
    private final PayWebhookEvent.Type type;

    public PayInvoiceEvent(Object source, PayInvoice invoice, PayWebhookEvent.Type type) {
        super(source);
        this.invoice = invoice;
        this.type = type;
    }

    public PayInvoice invoice() {
        return invoice;
    }

    public PayWebhookEvent.Type type() {
        return type;
    }
}
