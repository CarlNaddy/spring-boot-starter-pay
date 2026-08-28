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
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.payspring.admin.audit.PayAdminAuditLog;
import dev.payspring.admin.audit.PayAdminAuditLogRepository;
import dev.payspring.core.event.PaySubscriptionEvent;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import dev.payspring.core.model.PayWebhookEventLog;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.fake.FakePaymentProcessor;
import dev.payspring.core.processor.fake.FakeWebhooks;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * End-to-end admin UI: real Spring MVC + Spring Security, real PostgreSQL (an
 * in-process server, no Docker), the in-jar {@code db/migration/pay} +
 * {@code db/migration/pay_admin} run by Flyway and validated against the
 * entities. Uses the {@code FakePaymentProcessor} so actions have a processor to
 * call without network.
 */
@SpringBootTest(properties = {
        "pay.stripe.enabled=false",
        "pay.default-processor=fake",
        "spring.flyway.locations=classpath:db/migration/pay,classpath:db/migration/pay_admin",
        "spring.jpa.hibernate.ddl-auto=validate"
})
@AutoConfigureMockMvc
class PayAdminIntegrationTest {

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

        /** The host app's own chain for everything that is not an admin route. */
        @Bean
        @Order(100)
        SecurityFilterChain appChain(HttpSecurity http) throws Exception {
            http.securityMatcher("/public/**")
                    .authorizeHttpRequests(a -> a.anyRequest().permitAll())
                    .csrf(csrf -> csrf.disable());
            return http.build();
        }

        @Bean
        RecordingListener recordingListener() {
            return new RecordingListener();
        }

        @RestController
        static class PublicController {
            @GetMapping("/public/ping")
            String ping() {
                return "pong";
            }
        }
    }

    static class RecordingListener {
        final List<PaySubscriptionEvent> subscriptionEvents = new CopyOnWriteArrayList<>();

        @EventListener
        void onSubscription(PaySubscriptionEvent event) {
            subscriptionEvents.add(event);
        }
    }

    @Autowired MockMvc mvc;
    @Autowired PayCustomerRepository customers;
    @Autowired PayChargeRepository charges;
    @Autowired PaySubscriptionRepository subscriptions;
    @Autowired PayWebhookEventLogRepository webhookLog;
    @Autowired PayAdminAuditLogRepository auditLog;
    @Autowired RecordingListener listener;

    private PayCustomer newCustomer(String tag) {
        return customers.save(new PayCustomer("User", tag, "fake", "fake_cus_" + tag));
    }

    // --- access control (9.1) ------------------------------------------

    @Test
    void anonymousIsRedirectedToLogin() throws Exception {
        mvc.perform(get("/pay/admin")).andExpect(status().is3xxRedirection());
    }

    @Test
    void authenticatedWithoutAuthorityIsForbidden() throws Exception {
        mvc.perform(get("/pay/admin").with(user("bob").authorities(() -> "ROLE_USER")))
                .andExpect(status().isForbidden());
    }

    @Test
    void adminAuthoritySeesTheDashboard() throws Exception {
        mvc.perform(get("/pay/admin").with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Dashboard")));
    }

    // --- composition with the app chain (9.9) -------------------------

    @Test
    void nonAdminRoutesAreUnaffectedByTheAdminChain() throws Exception {
        mvc.perform(get("/public/ping")).andExpect(status().isOk())
                .andExpect(content().string("pong"));
    }

    // --- customer detail aggregation (9.2) ---------------------------

    @Test
    void customerDetailRendersNestedChargesAndSubscriptions() throws Exception {
        PayCustomer c = newCustomer("agg");
        subscriptions.save(new PaySubscription(c, "fake_sub_agg", "price_pro", "default",
                SubscriptionStatus.ACTIVE));
        PayCharge charge = new PayCharge(c, "fake_pi_agg", Money.of(1500, "USD"),
                PayCharge.ChargeStatus.SUCCEEDED);
        charges.save(charge);

        mvc.perform(get("/pay/admin/customers/" + c.getId()).with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("price_pro")))
                .andExpect(content().string(org.hamcrest.Matchers.containsString("USD 15.00")));
    }

    // --- refund action (9.3) ---------------------------------------

    @Test
    void refundActionCallsProcessorUpdatesChargeAndWritesAudit() throws Exception {
        PayCustomer c = newCustomer("ref");
        PayCharge charge = charges.save(new PayCharge(c, "fake_pi_ref", Money.of(2000, "USD"),
                PayCharge.ChargeStatus.SUCCEEDED));

        mvc.perform(post("/pay/admin/charges/" + charge.getId() + "/refund")
                        .param("amount", "500").with(admin()).with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/pay/admin/charges/" + charge.getId()));

        PayCharge after = charges.findById(charge.getId()).orElseThrow();
        assertThat(after.getAmountRefunded().minorUnits()).isEqualTo(500);
        assertThat(after.getStatus()).isEqualTo(PayCharge.ChargeStatus.PARTIALLY_REFUNDED);

        List<PayAdminAuditLog> rows = auditLog.findAll();
        assertThat(rows).anySatisfy(r -> {
            assertThat(r.getAction()).isEqualTo("refund");
            assertThat(r.getTargetId()).isEqualTo(charge.getId().toString());
            assertThat(r.getActor()).isEqualTo("admin");
            assertThat(r.getDetails()).containsEntry("amount", "500");
        });
    }

    // --- subscription actions (9.4) --------------------------------

    @Test
    void cancelActionIsAppliedAndAudited() throws Exception {
        PayCustomer c = newCustomer("can");
        PaySubscription sub = subscriptions.save(new PaySubscription(c, "fake_sub_can", "price_x",
                "default", SubscriptionStatus.ACTIVE));

        mvc.perform(post("/pay/admin/subscriptions/" + sub.getId() + "/cancel")
                        .param("atPeriodEnd", "false").with(admin()).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(subscriptions.findById(sub.getId()).orElseThrow().getStatus())
                .isEqualTo(SubscriptionStatus.CANCELED);
        assertThat(auditLog.findAll()).anyMatch(r -> r.getAction().equals("subscription.cancel")
                && r.getTargetId().equals(sub.getId().toString()));
    }

    @Test
    void swapActionIsAppliedAndAudited() throws Exception {
        PayCustomer c = newCustomer("swap");
        PaySubscription sub = subscriptions.save(new PaySubscription(c, "fake_sub_swap", "price_old",
                "default", SubscriptionStatus.ACTIVE));

        mvc.perform(post("/pay/admin/subscriptions/" + sub.getId() + "/swap")
                        .param("priceId", "price_new").with(admin()).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(subscriptions.findById(sub.getId()).orElseThrow().getPriceId()).isEqualTo("price_new");
        assertThat(auditLog.findAll()).anyMatch(r -> r.getAction().equals("subscription.swap"));
    }

    // --- webhook retry (9.5) --------------------------------------

    @Test
    void webhookRetryReRunsSyncAndDispatchAndIsSafeTwice() throws Exception {
        PayCustomer c = newCustomer("wh");
        PaySubscription sub = subscriptions.save(new PaySubscription(c, "fake_sub_wh", "price_x",
                "default", SubscriptionStatus.ACTIVE));
        String payload = FakeWebhooks.envelope(PayWebhookEvent.Type.SUBSCRIPTION_UPDATED,
                sub.getProcessorId(), "fake_evt_retry");
        PayWebhookEventLog entry = webhookLog.save(new PayWebhookEventLog("fake", "fake_evt_retry",
                PayWebhookEvent.Type.SUBSCRIPTION_UPDATED.name(), payload));

        listener.subscriptionEvents.clear();
        mvc.perform(post("/pay/admin/webhooks/" + entry.getId() + "/retry").with(admin()).with(csrf()))
                .andExpect(status().is3xxRedirection());
        mvc.perform(post("/pay/admin/webhooks/" + entry.getId() + "/retry").with(admin()).with(csrf()))
                .andExpect(status().is3xxRedirection());

        assertThat(listener.subscriptionEvents).hasSize(2);
        assertThat(auditLog.findAll()).filteredOn(r -> r.getAction().equals("webhook.retry")).hasSize(2);
        assertThat(subscriptions.findById(sub.getId())).isPresent();
    }

    // --- CSRF (9.6) --------------------------------------------

    @Test
    void actionPostWithoutCsrfTokenIsForbidden() throws Exception {
        PayCustomer c = newCustomer("csrf");
        PayCharge charge = charges.save(new PayCharge(c, "fake_pi_csrf", Money.of(1000, "USD"),
                PayCharge.ChargeStatus.SUCCEEDED));

        mvc.perform(post("/pay/admin/charges/" + charge.getId() + "/refund").with(admin()))
                .andExpect(status().isForbidden());

        assertThat(charges.findById(charge.getId()).orElseThrow().getAmountRefunded().minorUnits())
                .isZero();
    }

    // --- migration (9.10) -------------------------------------

    @Test
    void auditListViewRenders() throws Exception {
        mvc.perform(get("/pay/admin/audit").with(admin()))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.containsString("Audit log")));
    }

    private static org.springframework.test.web.servlet.request.RequestPostProcessor admin() {
        return user("admin").authorities(() -> "ROLE_PAY_ADMIN");
    }
}
