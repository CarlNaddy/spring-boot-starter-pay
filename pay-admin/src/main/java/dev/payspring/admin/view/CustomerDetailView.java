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
package dev.payspring.admin.view;

import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PaySubscription;
import java.util.List;

/** One customer plus every billing entity that points at it. */
public record CustomerDetailView(
        PayCustomer customer,
        List<PaySubscription> subscriptions,
        List<PayCharge> charges,
        List<PayPaymentMethod> paymentMethods,
        List<PayInvoice> invoices) {
}
