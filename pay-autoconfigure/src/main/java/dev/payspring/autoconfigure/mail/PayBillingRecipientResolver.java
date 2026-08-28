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
package dev.payspring.autoconfigure.mail;

import dev.payspring.core.model.PayCustomer;
import java.util.Optional;

/**
 * Resolves the address a billing email for {@code customer} should go to. The
 * default implementation returns {@link PayCustomer#getEmail()}; a host app can
 * declare its own bean to route (say) a team's invoices to a billing contact.
 * When it yields nothing the email is skipped with a log line, not an error.
 */
@FunctionalInterface
public interface PayBillingRecipientResolver {

    Optional<String> emailFor(PayCustomer customer);

    /** The default: the customer's own email address. */
    static PayBillingRecipientResolver customerEmail() {
        return customer -> Optional.ofNullable(customer.getEmail())
                .filter(email -> !email.isBlank());
    }
}
