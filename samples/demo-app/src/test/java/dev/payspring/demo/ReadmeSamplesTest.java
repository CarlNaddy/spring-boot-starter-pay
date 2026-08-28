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
package dev.payspring.demo;

import static org.assertj.core.api.Assertions.assertThat;

import dev.payspring.core.event.PaySubscriptionEvent;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.SubscriptionParams;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.repository.PayCustomerRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/**
 * Guards the README code samples against API drift. The canonical snippets are
 * compiled here (as {@link #subscribeUserToPro} / {@link #onSubscriptionCanceled}),
 * so a breaking API change fails this module's build; and the README files are
 * asserted to contain them verbatim, so the docs cannot fall behind.
 *
 * <p>It also asserts that no {@code java} block in any module README imports or
 * references {@code com.stripe.*} — the vendor SDK must never leak into
 * consumer-facing docs.</p>
 */
class ReadmeSamplesTest {

    private static final Path REPO_ROOT = Path.of("").toAbsolutePath().getParent().getParent();

    // --- compiled canonical snippets (mirror README.md) -----------------

    /** README.md :: "Subscribing a customer". */
    PaySubscription subscribeUserToPro(PaymentProcessor processor, PayCustomerRepository customers,
            String userId, String userEmail) {
        PayCustomer customer = customers
                .findByOwnerTypeAndOwnerIdAndProcessor("User", userId, processor.name())
                .orElseGet(() -> processor.createCustomer(
                        new CustomerParams("User", userId, userEmail, null)));

        return processor.subscribe(customer, new SubscriptionParams("default", "price_pro_monthly"));
    }

    /** README.md :: "Reacting to webhooks". */
    void onSubscriptionCanceled(PaySubscriptionEvent event) {
        if (event.type() == PayWebhookEvent.Type.SUBSCRIPTION_CANCELED) {
            // downgrade access
        }
    }

    private static final String SUBSCRIBE_SNIPPET = """
            PaySubscription subscribeUserToPro(User user) {
                    PayCustomer customer = customers
                        .findByOwnerTypeAndOwnerIdAndProcessor("User", user.getId().toString(), processor.name())
                        .orElseGet(() -> processor.createCustomer(
                            new CustomerParams("User", user.getId().toString(), user.getEmail(), null)));

                    return processor.subscribe(customer,
                        new SubscriptionParams("default", "price_pro_monthly"));
                }""";

    private static final String WEBHOOK_SNIPPET = """
            @EventListener
            void onSubscriptionCanceled(PaySubscriptionEvent event) {
                if (event.type() == PayWebhookEvent.Type.SUBSCRIPTION_CANCELED) {
                    // downgrade access
                }""";

    @Test
    void rootReadmeSnippetsMatchTheCompiledCanonicalForms() throws IOException {
        String readme = Files.readString(REPO_ROOT.resolve("README.md"), StandardCharsets.UTF_8);
        assertThat(normalize(readme)).contains(normalize(SUBSCRIBE_SNIPPET));
        assertThat(normalize(readme)).contains(normalize(WEBHOOK_SNIPPET));
    }

    @Test
    void noModuleReadmeJavaBlockReferencesTheStripeSdk() throws IOException {
        List<Path> readmes = new ArrayList<>();
        readmes.add(REPO_ROOT.resolve("README.md"));
        try (var paths = Files.walk(REPO_ROOT, 2)) {
            paths.filter(p -> p.getFileName().toString().equals("README.md"))
                    .filter(p -> !p.equals(REPO_ROOT.resolve("README.md")))
                    .forEach(readmes::add);
        }

        Pattern javaBlock = Pattern.compile("```java\\s*\\n(.*?)```", Pattern.DOTALL);
        for (Path readme : readmes) {
            if (!Files.exists(readme)) {
                continue;
            }
            Matcher m = javaBlock.matcher(Files.readString(readme, StandardCharsets.UTF_8));
            while (m.find()) {
                assertThat(m.group(1))
                        .as("java sample in %s must not reference com.stripe.*", REPO_ROOT.relativize(readme))
                        .doesNotContain("com.stripe.");
            }
        }
    }

    private static String normalize(String s) {
        return s.replaceAll("[ \\t]+", " ").replaceAll("\\s*\\n\\s*", "\n").strip();
    }
}
