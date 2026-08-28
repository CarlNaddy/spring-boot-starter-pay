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
package dev.payspring.core.processor;

import dev.payspring.core.exception.NoSuchPaymentProcessorException;
import dev.payspring.core.model.PayCustomer;
import java.util.Collection;
import java.util.Optional;

/**
 * Looks up the {@link PaymentProcessor} to use for an operation. Pay is
 * multi-processor by design: an application can wire Stripe and the
 * {@code FakePaymentProcessor} at once (prod vs. tests), or two live processors
 * during a migration. Every processor is keyed by its {@link PaymentProcessor#name()}
 * ({@code "stripe"}, {@code "fake"}, …); names are matched <strong>case-insensitively</strong>.
 *
 * <h2>Which processor runs an operation</h2>
 * <ul>
 *   <li><strong>An existing {@link PayCustomer}</strong> is always served by the
 *       processor named in {@link PayCustomer#getProcessor()} — use
 *       {@link #forCustomer(PayCustomer)}. A customer never migrates processors
 *       implicitly.</li>
 *   <li><strong>A brand-new customer</strong> (no {@code PayCustomer} row yet)
 *       is created on {@link #getDefault()}.</li>
 * </ul>
 *
 * <p>Adding a processor later is not a breaking change: it appears in
 * {@link #all()} and becomes reachable by name without touching existing
 * call sites.</p>
 *
 * @see DefaultPaymentProcessorRegistry
 */
public interface PaymentProcessorRegistry {

    /**
     * The processor registered under {@code name} (case-insensitive).
     *
     * @throws NoSuchPaymentProcessorException if no processor has that name
     */
    PaymentProcessor get(String name);

    /**
     * The processor registered under {@code name} (case-insensitive), or an empty
     * {@code Optional} if there is none. A {@code null} or blank name yields an
     * empty {@code Optional}.
     */
    Optional<PaymentProcessor> find(String name);

    /**
     * The processor for creating a <em>new</em> customer. When exactly one
     * processor is registered it is returned with no configuration; otherwise the
     * one named by {@code pay.default-processor} is returned.
     *
     * @throws IllegalStateException if the choice is ambiguous (several
     *     processors, no configured default) or the configured default names no
     *     registered processor — the message lists the available names
     */
    PaymentProcessor getDefault();

    /** An unmodifiable view of every registered processor, in registration order. */
    Collection<PaymentProcessor> all();

    /**
     * The processor that owns {@code customer}, i.e. {@code get(customer.getProcessor())}.
     * Use this for every operation on an already-persisted customer.
     *
     * @throws NoSuchPaymentProcessorException if the customer's processor is no
     *     longer registered
     */
    default PaymentProcessor forCustomer(PayCustomer customer) {
        return get(customer.getProcessor());
    }
}
