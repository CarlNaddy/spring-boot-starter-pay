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
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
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
import org.hamcrest.Matchers;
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

/** {@code pay.admin.read-only=true}: browse works, every action route is 403, action controls are gone. */
@SpringBootTest(properties = {
        "pay.stripe.enabled=false",
        "pay.default-processor=fake",
        "pay.admin.read-only=true",
        "spring.flyway.locations=classpath:db/migration/pay,classpath:db/migration/pay_admin",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
class PayAdminReadOnlyIntegrationTest {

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
    @Autowired PayCustomerRepository customers;
    @Autowired PayChargeRepository charges;

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return user("admin").authorities(() -> "ROLE_PAY_ADMIN");
    }

    @Test
    void browseViewsStillRender() throws Exception {
        mvc.perform(get("/pay/admin").with(admin())).andExpect(status().isOk());
        mvc.perform(get("/pay/admin/charges").with(admin())).andExpect(status().isOk());
    }

    @Test
    void refundRouteIsForbiddenAndButtonsAreAbsent() throws Exception {
        PayCustomer c = customers.save(new PayCustomer("User", "ro", "fake", "fake_cus_ro"));
        PayCharge charge = charges.save(new PayCharge(c, "fake_pi_ro", Money.of(1000, "USD"),
                PayCharge.ChargeStatus.SUCCEEDED));

        mvc.perform(post("/pay/admin/charges/" + charge.getId() + "/refund")
                        .param("amount", "100").with(admin()).with(csrf()))
                .andExpect(status().isForbidden());

        mvc.perform(get("/pay/admin/charges/" + charge.getId()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(Matchers.not(Matchers.containsString("Refund</button>"))))
                .andExpect(content().string(Matchers.containsString("Read-only mode")));

        assertThat(charges.findById(charge.getId()).orElseThrow().getAmountRefunded().minorUnits())
                .isZero();
    }
}
