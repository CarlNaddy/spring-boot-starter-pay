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
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * The standard {@link PaymentProcessorRegistry}: an immutable, case-insensitive
 * index over the {@link PaymentProcessor} beans wired into the application.
 *
 * <p>Constructed from the discovered processors plus the configured default name
 * (the {@code pay.default-processor} property; {@code null} or blank when unset).
 * Construction fails fast — before the application is up — when the processor set
 * is empty or contains a duplicate name, so a misconfiguration never surfaces as
 * an NPE at first charge.</p>
 *
 * <p>The autoconfiguration module builds this bean from
 * {@code List<PaymentProcessor>}; this class carries no Spring Boot dependency
 * and is directly usable in tests.</p>
 */
public final class DefaultPaymentProcessorRegistry implements PaymentProcessorRegistry {

    /** Keyed by lower-cased {@link PaymentProcessor#name()}; insertion order preserved. */
    private final Map<String, PaymentProcessor> byName;
    private final String defaultName;

    /**
     * @param processors  every registered processor; must be non-empty with
     *                    case-insensitively unique {@link PaymentProcessor#name()}s
     * @param defaultName the configured default processor name, or {@code null}/blank
     *                    when unset (allowed only when a single processor is registered)
     * @throws IllegalStateException if {@code processors} is empty or two share a name
     */
    public DefaultPaymentProcessorRegistry(Collection<PaymentProcessor> processors, String defaultName) {
        if (processors == null || processors.isEmpty()) {
            throw new IllegalStateException(
                    "No PaymentProcessor is registered. Wire at least one adapter "
                            + "(e.g. the Stripe processor, or FakePaymentProcessor for tests).");
        }
        Map<String, PaymentProcessor> index = new LinkedHashMap<>();
        for (PaymentProcessor processor : processors) {
            String key = normalize(processor.name());
            if (key == null) {
                throw new IllegalStateException(
                        "PaymentProcessor " + processor.getClass().getName() + " has a null or blank name().");
            }
            PaymentProcessor clash = index.putIfAbsent(key, processor);
            if (clash != null) {
                throw new IllegalStateException(
                        "Two PaymentProcessors are registered under the name '" + processor.name()
                                + "' (case-insensitive): " + clash.getClass().getName() + " and "
                                + processor.getClass().getName() + ". Processor names must be unique.");
            }
        }
        this.byName = Collections.unmodifiableMap(index);
        this.defaultName = normalize(defaultName);
    }

    @Override
    public PaymentProcessor get(String name) {
        return find(name).orElseThrow(() -> new NoSuchPaymentProcessorException(
                "No PaymentProcessor named '" + name + "'. Registered: " + availableNames() + "."));
    }

    @Override
    public Optional<PaymentProcessor> find(String name) {
        String key = normalize(name);
        return key == null ? Optional.empty() : Optional.ofNullable(byName.get(key));
    }

    @Override
    public PaymentProcessor getDefault() {
        if (defaultName != null) {
            PaymentProcessor configured = byName.get(defaultName);
            if (configured != null) {
                return configured;
            }
            throw new IllegalStateException(
                    "pay.default-processor is set to '" + defaultName + "' but no such processor is registered. "
                            + "Registered: " + availableNames() + ".");
        }
        if (byName.size() == 1) {
            return byName.values().iterator().next();
        }
        throw new IllegalStateException(
                "Multiple PaymentProcessors are registered (" + availableNames()
                        + ") and no default is configured. Set pay.default-processor to one of them.");
    }

    @Override
    public Collection<PaymentProcessor> all() {
        return Collections.unmodifiableCollection(byName.values());
    }

    private String availableNames() {
        return byName.values().stream().map(PaymentProcessor::name).toList().toString();
    }

    private static String normalize(String name) {
        if (name == null) {
            return null;
        }
        String trimmed = name.trim();
        return trimmed.isEmpty() ? null : trimmed.toLowerCase(Locale.ROOT);
    }
}
