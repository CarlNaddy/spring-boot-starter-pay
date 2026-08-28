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
package dev.payspring.admin.autoconfigure.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.fake.FakePaymentProcessor;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.Statement;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Custom {@code pay.admin.path} and {@code pay.admin.required-authority} are
 * honoured, and the {@code db/migration/pay_admin} migration creates
 * {@code pay_admin_audit_log} with its two indexes on an empty database.
 */
@SpringBootTest(properties = {
        "pay.stripe.enabled=false",
        "pay.default-processor=fake",
        "pay.admin.path=/ops/billing",
        "pay.admin.required-authority=billing-admin",
        "spring.flyway.locations=classpath:db/migration/pay,classpath:db/migration/pay_admin",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
class PayAdminCustomConfigIntegrationTest {

    private static final EmbeddedPostgres POSTGRES = start();

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException("Could not start embedded PostgreSQL", e);
        }
    }

    @AfterAll
    static void stop() throws IOException {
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
    }

    @Autowired MockMvc mvc;
    @Autowired DataSource dataSource;

    @Test
    void servedUnderTheCustomPathAndGuardedByTheCustomAuthority() throws Exception {
        mvc.perform(get("/ops/billing").with(user("ops").authorities(() -> "billing-admin")))
                .andExpect(status().isOk());
        mvc.perform(get("/ops/billing").with(user("nope").authorities(() -> "ROLE_USER")))
                .andExpect(status().isForbidden());
        // The default path is not mapped when a custom one is configured.
        mvc.perform(get("/pay/admin/subscriptions").with(user("ops").authorities(() -> "billing-admin")))
                .andExpect(status().isNotFound());
    }

    @Test
    void migrationCreatesAuditTableWithBothIndexes() throws Exception {
        try (Connection cx = dataSource.getConnection(); Statement st = cx.createStatement()) {
            try (ResultSet rs = st.executeQuery(
                    "select 1 from information_schema.tables where table_name = 'pay_admin_audit_log'")) {
                assertThat(rs.next()).as("pay_admin_audit_log exists").isTrue();
            }
            int indexes = 0;
            try (ResultSet rs = st.executeQuery(
                    "select indexname from pg_indexes where tablename = 'pay_admin_audit_log'")) {
                while (rs.next()) {
                    indexes++;
                }
            }
            // primary key + target index + at index
            assertThat(indexes).isGreaterThanOrEqualTo(3);
        }
    }
}
