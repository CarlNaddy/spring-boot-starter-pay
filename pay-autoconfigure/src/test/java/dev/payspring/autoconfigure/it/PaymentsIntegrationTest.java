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
package dev.payspring.autoconfigure.it;

import static org.assertj.core.api.Assertions.assertThat;

import dev.payspring.core.event.PayRawWebhookEvent;
import dev.payspring.core.event.PaySubscriptionEvent;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.processor.fake.FakePaymentProcessor;
import dev.payspring.core.processor.fake.FakeWebhooks;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import io.micrometer.core.instrument.MeterRegistry;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * End-to-end: real Spring context, real PostgreSQL (an in-process server via
 * {@code embedded-postgres} — no Docker), the in-jar Flyway migration validated
 * against the entities ({@code ddl-auto=validate}), and the webhook endpoint.
 */
@SpringBootTest(
        webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "pay.stripe.enabled=false",
                "pay.default-processor=fake",
                "spring.flyway.locations=classpath:db/migration/pay",
                "spring.jpa.hibernate.ddl-auto=validate"
        })
class PaymentsIntegrationTest {

    private static final EmbeddedPostgres POSTGRES = start();

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
    }

    @AfterAll
    static void stopPostgres() throws IOException {
        POSTGRES.close();
    }

    @DynamicPropertySource
    static void datasource(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
    }

    @SpringBootApplication
    static class TestApp {

        @Bean
        PaymentProcessor fakePaymentProcessor(PayCustomerRepository customers, PayChargeRepository charges,
                PaySubscriptionRepository subscriptions, PayPaymentMethodRepository paymentMethods,
                PayInvoiceRepository invoices, PayPriceRepository prices) {
            return new FakePaymentProcessor(customers, charges, subscriptions, paymentMethods, invoices, prices);
        }

        @Bean
        MeterRegistry meterRegistry() {
            return new SimpleMeterRegistry();
        }

        @Bean
        RecordingListener recordingListener() {
            return new RecordingListener();
        }
    }

    static class RecordingListener {
        final List<PaySubscriptionEvent> subscriptionEvents = new CopyOnWriteArrayList<>();

        @EventListener
        void onSubscription(PaySubscriptionEvent event) {
            subscriptionEvents.add(event);
        }

        @EventListener
        void alwaysThrows(PayRawWebhookEvent event) {
            throw new IllegalStateException("deliberately broken listener for " + event.processorEventId());
        }
    }

    @Autowired TestRestTemplate rest;
    @Autowired PaymentProcessorRegistry registry;
    @Autowired PaySubscriptionRepository subscriptions;
    @Autowired PayCustomerRepository customers;
    @Autowired MeterRegistry meters;
    @Autowired RecordingListener listener;
    @Autowired DataSource dataSource;

    @Test
    void contextStartsWithFakeAsTheRegistryDefault() {
        assertThat(registry.getDefault().name()).isEqualTo("fake");
    }

    @Test
    void migrationCreatesEverySevenTableWithItsUniqueIndexes() throws Exception {
        try (var connection = dataSource.getConnection(); var st = connection.createStatement()) {
            Set<String> tables = new HashSet<>();
            try (var rs = st.executeQuery(
                    "select table_name from information_schema.tables where table_schema = 'public'")) {
                while (rs.next()) {
                    tables.add(rs.getString(1));
                }
            }
            assertThat(tables).contains("pay_customers", "pay_charges", "pay_subscriptions",
                    "pay_payment_methods", "pay_invoices", "pay_prices", "pay_webhook_event_log");

            assertThat(hasUniqueIndex(st, "pay_webhook_event_log", "processor_event_id"))
                    .as("unique (processor, processor_event_id) on pay_webhook_event_log").isTrue();
            assertThat(hasUniqueIndex(st, "pay_prices", "processor_id"))
                    .as("unique (processor, processor_id) on pay_prices").isTrue();
        }
    }

    private static boolean hasUniqueIndex(java.sql.Statement st, String table, String column) throws Exception {
        try (var rs = st.executeQuery("select indexdef from pg_indexes where tablename = '" + table + "'")) {
            while (rs.next()) {
                String def = rs.getString(1).toLowerCase();
                if (def.contains("unique") && def.contains(column)) {
                    return true;
                }
            }
        }
        return false;
    }

    @Test
    void webhookDeliversDispatchesAndDeduplicates() {
        PayCustomer customer = customers.save(new PayCustomer("User", "42", "fake", "fake_cus_it"));
        PaySubscription sub = subscriptions.save(new PaySubscription(customer, "fake_sub_it", "price_x",
                "default", PaySubscription.SubscriptionStatus.ACTIVE));

        String eventId = FakeWebhooks.newEventId();
        String body = FakeWebhooks.envelope(PayWebhookEvent.Type.SUBSCRIPTION_CANCELED,
                sub.getProcessorId(), eventId);

        ResponseEntity<Void> first = rest.postForEntity("/pay/webhooks/fake", body, Void.class);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listener.subscriptionEvents).hasSize(1);

        // A deliberately broken PayRawWebhookEvent listener fired, yet the delivery still 200s.
        ResponseEntity<Void> replay = rest.postForEntity("/pay/webhooks/fake", body, Void.class);
        assertThat(replay.getStatusCode()).isEqualTo(HttpStatus.CONFLICT);
        assertThat(listener.subscriptionEvents).hasSize(1);

        assertThat(meters.get("pay.webhooks.received")
                .tags("type", "SUBSCRIPTION_CANCELED", "processor", "fake")
                .counter().count()).isEqualTo(1.0);
    }

    @Test
    void unknownProcessorPathIs404() {
        ResponseEntity<Void> response = rest.postForEntity("/pay/webhooks/paddle", "{}", Void.class);
        assertThat(response.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND);
    }
}
