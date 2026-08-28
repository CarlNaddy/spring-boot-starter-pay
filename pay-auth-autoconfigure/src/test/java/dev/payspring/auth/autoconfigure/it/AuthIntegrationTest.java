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
package dev.payspring.auth.autoconfigure.it;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestBuilders.formLogin;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.fake.FakePaymentProcessor;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.mail.LoggingPayEmailSender;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.sql.DataSource;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest {

    private static final EmbeddedPostgres POSTGRES = start();
    private static final Pattern TOKEN = Pattern.compile("token=([A-Za-z0-9_-]+)");

    private static EmbeddedPostgres start() {
        try {
            return EmbeddedPostgres.start();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @AfterAll
    static void stop() throws IOException {
        POSTGRES.close();
    }

    @DynamicPropertySource
    static void props(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "postgres");
        registry.add("spring.flyway.locations", () -> "classpath:db/migration/pay_auth,classpath:db/migration/pay");
        registry.add("spring.jpa.hibernate.ddl-auto", () -> "validate");
        registry.add("pay.auth.base-url", () -> "http://localhost");
        registry.add("pay.auth.lockout.max-attempts", () -> "3");
        registry.add("pay.stripe.enabled", () -> "false");
        registry.add("pay.default-processor", () -> "fake");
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
    @Autowired PayUserRepository users;
    @Autowired PayCustomerRepository customers;
    @Autowired DataSource dataSource;

    private ListAppender<ILoggingEvent> mailLog;

    @BeforeEach
    void captureMail() {
        mailLog = new ListAppender<>();
        mailLog.start();
        ((Logger) LoggerFactory.getLogger(LoggingPayEmailSender.class)).addAppender(mailLog);
    }

    @AfterEach
    void detach() {
        ((Logger) LoggerFactory.getLogger(LoggingPayEmailSender.class)).detachAppender(mailLog);
        users.deleteAll();
    }

    private String lastMailedToken() {
        for (int i = mailLog.list.size() - 1; i >= 0; i--) {
            Matcher m = TOKEN.matcher(mailLog.list.get(i).getFormattedMessage());
            if (m.find()) {
                return m.group(1);
            }
        }
        throw new AssertionError("no token found in the captured mail log");
    }

    @Test
    void registerThenVerifyThenLoginSucceeds() throws Exception {
        mvc.perform(post("/pay/auth/register").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"ada@example.com\",\"password\":\"a-strong-passphrase\"}"))
                .andExpect(status().isCreated());

        // Login before verification is rejected (disabled account).
        mvc.perform(formLogin("/pay/auth/login").user("ada@example.com").password("a-strong-passphrase"))
                .andExpect(status().isUnauthorized());

        mvc.perform(get("/pay/auth/verify").param("token", lastMailedToken()))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "/"));

        mvc.perform(formLogin("/pay/auth/login").user("ada@example.com").password("a-strong-passphrase"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void passwordResetFlowEndToEnd() throws Exception {
        seedVerifiedUser("bob@example.com", "the-old-passphrase");

        mvc.perform(post("/pay/auth/password-reset/request").with(csrf()).contentType("application/json")
                .content("{\"email\":\"bob@example.com\"}")).andExpect(status().isAccepted());

        mvc.perform(post("/pay/auth/password-reset/confirm").with(csrf()).contentType("application/json")
                        .content("{\"token\":\"" + lastMailedToken()
                                + "\",\"newPassword\":\"a-fresh-strong-passphrase\"}"))
                .andExpect(status().isNoContent());

        mvc.perform(formLogin("/pay/auth/login").user("bob@example.com").password("a-fresh-strong-passphrase"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    void lockoutAfterThreeBadLogins() throws Exception {
        seedVerifiedUser("carl@example.com", "carls-strong-passphrase");

        for (int i = 0; i < 3; i++) {
            mvc.perform(formLogin("/pay/auth/login").user("carl@example.com").password("wrong"))
                    .andExpect(status().isUnauthorized());
        }
        assertThat(users.findByEmailIgnoreCase("carl@example.com").orElseThrow().getLockedUntil()).isNotNull();

        mvc.perform(formLogin("/pay/auth/login").user("carl@example.com").password("carls-strong-passphrase"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void changePasswordRequiresCsrf() throws Exception {
        mvc.perform(post("/pay/auth/change-password").with(user("ada@example.com"))
                        .contentType("application/json")
                        .content("{\"currentPassword\":\"x-passphrase\",\"newPassword\":\"y-strong-passphrase\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void resetRequestForUnknownAndKnownEmailAreIndistinguishable() throws Exception {
        seedVerifiedUser("known@example.com", "known-strong-passphrase");

        mvc.perform(post("/pay/auth/password-reset/request").with(csrf()).contentType("application/json")
                .content("{\"email\":\"unknown@example.com\"}")).andExpect(status().isAccepted());
        mvc.perform(post("/pay/auth/password-reset/request").with(csrf()).contentType("application/json")
                .content("{\"email\":\"known@example.com\"}")).andExpect(status().isAccepted());
    }

    @Test
    void migrationCreatesTheUniqueTokenIndexes() throws Exception {
        try (var c = dataSource.getConnection(); var st = c.createStatement();
                var rs = st.executeQuery("select indexdef from pg_indexes where tablename = 'pay_users'")) {
            boolean resetIdx = false;
            boolean verifyIdx = false;
            while (rs.next()) {
                String def = rs.getString(1).toLowerCase();
                resetIdx |= def.contains("unique") && def.contains("password_reset_token");
                verifyIdx |= def.contains("unique") && def.contains("email_verification_token");
            }
            assertThat(resetIdx).as("unique password_reset_token index").isTrue();
            assertThat(verifyIdx).as("unique email_verification_token index").isTrue();
        }
    }

    @Test
    void registrationBridgesToAPayCustomerExactlyOnce() throws Exception {
        mvc.perform(post("/pay/auth/register").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"dana@example.com\",\"password\":\"danas-strong-passphrase\"}"))
                .andExpect(status().isCreated());

        PayUser user = users.findByEmailIgnoreCase("dana@example.com").orElseThrow();
        assertThat(customers.findByOwnerTypeAndOwnerIdAndProcessor("PayUser", user.getId().toString(), "fake"))
                .isPresent();
        assertThat(customers.findByOwnerTypeAndOwnerId("PayUser", user.getId().toString())).hasSize(1);
    }

    private void seedVerifiedUser(String email, String rawPassword) throws Exception {
        mvc.perform(post("/pay/auth/register").with(csrf()).contentType("application/json")
                        .content("{\"email\":\"" + email + "\",\"password\":\"" + rawPassword + "\"}"))
                .andExpect(status().isCreated());
        mvc.perform(get("/pay/auth/verify").param("token", lastMailedToken()));
        mailLog.list.clear();
    }
}
