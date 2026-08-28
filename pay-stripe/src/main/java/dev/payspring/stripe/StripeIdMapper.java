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

import com.stripe.model.Customer;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * The single implementation of encoding a {@code pay-core} owner reference
 * ({@code ownerType}, {@code ownerId}) into Stripe customer metadata and reading
 * it back. Customer creation, customer updates, and webhook customer resolution
 * all go through here so the key names never drift.
 */
public class StripeIdMapper {

    /** Metadata key holding the host application's owner discriminator. */
    public static final String OWNER_TYPE_KEY = "ownerType";
    /** Metadata key holding the host application's owner id. */
    public static final String OWNER_ID_KEY = "ownerId";

    /** A decoded owner reference read back from Stripe customer metadata. */
    public record OwnerRef(String ownerType, String ownerId) {
    }

    /** Metadata map to send on {@code Customer.create} / {@code Customer.update}. */
    public Map<String, String> encode(String ownerType, String ownerId) {
        Map<String, String> metadata = new LinkedHashMap<>();
        metadata.put(OWNER_TYPE_KEY, ownerType);
        metadata.put(OWNER_ID_KEY, ownerId);
        return metadata;
    }

    /**
     * Read the owner reference back from a Stripe {@link Customer}. Returns empty
     * when either key is missing (a customer created outside this library).
     */
    public Optional<OwnerRef> ownerRef(Customer customer) {
        Map<String, String> metadata = customer == null ? null : customer.getMetadata();
        if (metadata == null) {
            return Optional.empty();
        }
        String ownerType = metadata.get(OWNER_TYPE_KEY);
        String ownerId = metadata.get(OWNER_ID_KEY);
        if (ownerType == null || ownerId == null) {
            return Optional.empty();
        }
        return Optional.of(new OwnerRef(ownerType, ownerId));
    }
}
