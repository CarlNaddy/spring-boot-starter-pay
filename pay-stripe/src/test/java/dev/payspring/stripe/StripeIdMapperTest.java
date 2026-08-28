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
package dev.payspring.stripe;

import static org.assertj.core.api.Assertions.assertThat;

import com.stripe.model.Customer;
import java.util.Map;
import org.junit.jupiter.api.Test;

class StripeIdMapperTest {

    private final StripeIdMapper mapper = new StripeIdMapper();

    @Test
    void encodesOwnerReferenceIntoMetadata() {
        assertThat(mapper.encode("Team", "42"))
                .containsEntry("ownerType", "Team")
                .containsEntry("ownerId", "42");
    }

    @Test
    void roundTripsThroughCustomerMetadata() {
        Customer customer = new Customer();
        customer.setMetadata(mapper.encode("Team", "42"));

        assertThat(mapper.ownerRef(customer)).hasValueSatisfying(ref -> {
            assertThat(ref.ownerType()).isEqualTo("Team");
            assertThat(ref.ownerId()).isEqualTo("42");
        });
    }

    @Test
    void returnsEmptyWhenKeysAreMissing() {
        Customer noMetadata = new Customer();
        assertThat(mapper.ownerRef(noMetadata)).isEmpty();

        Customer partial = new Customer();
        partial.setMetadata(Map.of("ownerType", "Team"));
        assertThat(mapper.ownerRef(partial)).isEmpty();
    }
}
