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
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.processor.fake.FakeWebhooks;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.mail.PayEmail;
import dev.payspring.mail.PayEmailSender;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.CookieManager;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.EventListener;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

/**
 * The sample's full journey against a real HTTP server, the
 * {@code FakePaymentProcessor}, and a real in-process PostgreSQL (no Docker):
 * register → verify (token captured from the email sender) → login → subscribe →
 * simulated {@code SUBSCRIPTION_CREATED} webhook → assert the sample's listener
 * fired, and that a replay is a {@code 409} that does not fire it again.
 */
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles({"demo-fake", "test"})
class DemoJourneyIntegrationTest {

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

    @TestConfiguration
    static class Beans {
        final List<PayEmail> sent = new CopyOnWriteArrayList<>();
        final List<PaySubscriptionEvent> subscriptionEvents = new CopyOnWriteArrayList<>();

        @Bean
        PayEmailSender capturingEmailSender() {
            return sent::add;
        }

        @Bean
        Object recordingListener() {
            return new Object() {
                @EventListener
                void on(PaySubscriptionEvent event) {
                    subscriptionEvents.add(event);
                }
            };
        }
    }

    @LocalServerPort int port;
    @Autowired Beans beans;
    @Autowired PaySubscriptionRepository subscriptions;

    private final CookieManager cookies = new CookieManager();
    private final HttpClient http = HttpClient.newBuilder().cookieHandler(cookies)
            .followRedirects(HttpClient.Redirect.NEVER).build();

    private String url(String path) {
        return "http://localhost:" + port + path;
    }

    private String csrf() throws Exception {
        // Fetch a rendered page and read the token from its <meta> tag; this also
        // makes the server persist the XSRF-TOKEN cookie for the POST that follows.
        HttpResponse<String> page = http.send(
                HttpRequest.newBuilder(URI.create(url("/register"))).GET().build(),
                BodyHandlers.ofString());
        assertThat(page.statusCode()).as("GET /register body:\n%s", page.body()).isEqualTo(200);
        Matcher m = Pattern.compile("name=\"_csrf\" content=\"([^\"]+)\"").matcher(page.body());
        assertThat(m.find()).as("csrf meta tag present").isTrue();
        return m.group(1);
    }

    @Test
    void fullJourney() throws Exception {
        String email = "journey@example.com";
        String password = "correct horse battery staple";

        // 1. Register (JSON, CSRF header).
        HttpResponse<String> register = http.send(HttpRequest.newBuilder(URI.create(url("/pay/auth/register")))
                .header("Content-Type", "application/json")
                .header("X-XSRF-TOKEN", csrf())
                .POST(BodyPublishers.ofString(
                        "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}"))
                .build(), BodyHandlers.ofString());
        assertThat(register.statusCode()).isBetween(200, 299);

        // 2. Verify using the token from the captured email.
        assertThat(beans.sent).hasSize(1);
        String token = extractToken(beans.sent.get(0).textBody());
        HttpResponse<String> verify = http.send(HttpRequest.newBuilder(
                URI.create(url("/pay/auth/verify?token=" + token))).GET().build(), BodyHandlers.ofString());
        assertThat(verify.statusCode()).isBetween(200, 399);

        // 3. Log in (form POST, CSRF header).
        HttpResponse<String> login = http.send(HttpRequest.newBuilder(URI.create(url("/pay/auth/login")))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-XSRF-TOKEN", csrf())
                .POST(BodyPublishers.ofString("username=" + enc(email) + "&password=" + enc(password)))
                .build(), BodyHandlers.ofString());
        assertThat(login.statusCode()).isIn(200, 302);

        // 4. Subscribe (direct SPI form).
        HttpResponse<String> subscribe = http.send(HttpRequest.newBuilder(URI.create(url("/billing/subscribe")))
                .header("Content-Type", "application/x-www-form-urlencoded")
                .header("X-XSRF-TOKEN", csrf())
                .POST(BodyPublishers.ofString("priceId=price_standard"))
                .build(), BodyHandlers.ofString());
        assertThat(subscribe.statusCode()).isIn(200, 302);

        PaySubscription created = subscriptions
                .findByCustomer_OwnerTypeAndCustomer_OwnerId("DemoUser", email)
                .stream().findFirst().orElseThrow();

        // 5. Simulated webhook -> the sample's listener fires.
        String body = FakeWebhooks.envelope(PayWebhookEvent.Type.SUBSCRIPTION_CREATED,
                created.getProcessorId(), "fake_evt_journey");
        HttpResponse<String> hook = http.send(HttpRequest.newBuilder(URI.create(url("/pay/webhooks/fake")))
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body)).build(), BodyHandlers.ofString());
        assertThat(hook.statusCode()).isEqualTo(200);
        assertThat(beans.subscriptionEvents).hasSize(1);
        assertThat(beans.subscriptionEvents.get(0).type())
                .isEqualTo(PayWebhookEvent.Type.SUBSCRIPTION_CREATED);

        // 6. Replay -> 409, listener not fired again.
        HttpResponse<String> replay = http.send(HttpRequest.newBuilder(URI.create(url("/pay/webhooks/fake")))
                .header("Content-Type", "application/json")
                .POST(BodyPublishers.ofString(body)).build(), BodyHandlers.ofString());
        assertThat(replay.statusCode()).isEqualTo(409);
        assertThat(beans.subscriptionEvents).hasSize(1);
    }

    private static String extractToken(String textBody) {
        Matcher m = Pattern.compile("verify\\?token=([A-Za-z0-9_\\-]+)").matcher(textBody);
        assertThat(m.find()).as("verification link in email body").isTrue();
        return m.group(1);
    }

    private static String enc(String s) {
        return java.net.URLEncoder.encode(s, java.nio.charset.StandardCharsets.UTF_8);
    }
}
