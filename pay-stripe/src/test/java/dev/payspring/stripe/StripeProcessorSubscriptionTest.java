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

import static com.github.tomakehurst.wiremock.client.WireMock.delete;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.okJson;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlPathEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import dev.payspring.core.model.CustomerParams;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import dev.payspring.core.model.SubscriptionParams;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StripeProcessorSubscriptionTest extends AbstractStripeWireMockTest {

    private PayCustomer customer;

    @BeforeEach
    void createCustomer() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/customers")).willReturn(okJson(fixture("customer_create.json"))));
        customer = processor.createCustomer(new CustomerParams("User", "42", "ada@example.com", "Ada"));
    }

    private PaySubscription subscribeWithTrial() {
        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions"))
                .willReturn(okJson(fixture("subscription_trialing.json"))));
        return processor.subscribe(customer, new SubscriptionParams("default", "price_basic", 14, null, null));
    }

    @Test
    void subscribeThenSwapThenCancelImmediately() {
        PaySubscription sub = subscribeWithTrial();
        assertThat(sub.getStatus()).isEqualTo(SubscriptionStatus.TRIALING);
        assertThat(sub.getTrialEndsAt()).isNotNull();
        assertThat(sub.getPriceId()).isEqualTo("price_basic");

        wireMock.stubFor(get(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_trialing.json"))));
        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_active_pro.json"))));
        PaySubscription swapped = processor.swapPlan(sub, "price_pro");
        assertThat(swapped.getPriceId()).isEqualTo("price_pro");
        assertThat(swapped.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);

        wireMock.stubFor(delete(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_canceled.json"))));
        PaySubscription canceled = processor.cancelSubscription(swapped, false);
        assertThat(canceled.getStatus()).isEqualTo(SubscriptionStatus.CANCELED);
        assertThat(canceled.getEndedAt()).isNotNull();

        assertThat(repos.subscriptions.findByProcessorId("sub_test_1"))
                .hasValueSatisfying(row -> assertThat(row.getStatus()).isEqualTo(SubscriptionStatus.CANCELED));
    }

    @Test
    void cancelAtPeriodEndKeepsSubscriptionActive() {
        PaySubscription sub = subscribeWithTrial();
        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_cancel_at_period_end.json"))));

        PaySubscription pending = processor.cancelSubscription(sub, true);

        assertThat(pending.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
        assertThat(pending.isCancelAtPeriodEnd()).isTrue();
    }

    @Test
    void resumeClearsPendingCancellation() {
        PaySubscription sub = subscribeWithTrial();
        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_cancel_at_period_end.json"))));
        PaySubscription pending = processor.cancelSubscription(sub, true);
        assertThat(pending.isCancelAtPeriodEnd()).isTrue();

        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_active_pro.json"))));
        PaySubscription resumed = processor.resume(pending);

        assertThat(resumed.isCancelAtPeriodEnd()).isFalse();
        assertThat(resumed.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }

    @Test
    void pauseAndUnpauseToggleStatus() {
        PaySubscription sub = subscribeWithTrial();
        wireMock.stubFor(post(urlPathEqualTo("/v1/subscriptions/sub_test_1"))
                .willReturn(okJson(fixture("subscription_active_pro.json"))));

        PaySubscription paused = processor.pause(sub);
        assertThat(paused.getStatus()).isEqualTo(SubscriptionStatus.PAUSED);

        PaySubscription resumed = processor.unpause(paused);
        assertThat(resumed.getStatus()).isEqualTo(SubscriptionStatus.ACTIVE);
    }
}
