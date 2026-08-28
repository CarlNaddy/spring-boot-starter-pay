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
package dev.payspring.autoconfigure;

import jakarta.annotation.PostConstruct;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * Everything under the {@code pay.*} namespace. Invalid combinations are caught
 * at startup by {@link #validate()} (a plain {@code @PostConstruct} check, so no
 * Bean Validation provider is required) rather than surfacing as an NPE on the
 * first charge.
 */
@ConfigurationProperties(prefix = "pay")
public class PayProperties {

    /** Business name shown in billing emails; falls back to a generic label when unset. */
    private String businessName;

    /** Whether to auto-register the {@code POST ${pay.webhook-path}/{processor}} endpoint. */
    private boolean autoWebhookEndpoint = true;

    /** Base path the webhook controller is mounted under. */
    private String webhookPath = "/pay/webhooks";

    /**
     * Name of the processor that unqualified operations (new customers) use.
     * Optional when exactly one processor is registered.
     */
    private String defaultProcessor;

    @NestedConfigurationProperty
    private final Metrics metrics = new Metrics();

    @NestedConfigurationProperty
    private final Checkout checkout = new Checkout();

    @NestedConfigurationProperty
    private final Stripe stripe = new Stripe();

    /**
     * Fail fast on an unusable combination: Stripe enabled with no API key, or
     * the webhook endpoint enabled for Stripe with no signing secret.
     */
    @PostConstruct
    public void validate() {
        if (stripe.enabled && isBlank(stripe.apiKey)) {
            throw new IllegalStateException(
                    "pay.stripe.api-key must be set when pay.stripe.enabled is true. "
                            + "Set the key, or add pay.stripe.enabled=false to run without Stripe.");
        }
        if (stripe.enabled && autoWebhookEndpoint && isBlank(stripe.webhookSecret)) {
            throw new IllegalStateException(
                    "pay.stripe.webhook-secret must be set when the webhook endpoint is enabled. "
                            + "Set the secret, or add pay.auto-webhook-endpoint=false to disable the endpoint.");
        }
    }

    private static boolean isBlank(String value) {
        return value == null || value.isBlank();
    }

    public String getBusinessName() {
        return businessName;
    }

    public void setBusinessName(String businessName) {
        this.businessName = businessName;
    }

    public boolean isAutoWebhookEndpoint() {
        return autoWebhookEndpoint;
    }

    public void setAutoWebhookEndpoint(boolean value) {
        this.autoWebhookEndpoint = value;
    }

    public String getWebhookPath() {
        return webhookPath;
    }

    public void setWebhookPath(String value) {
        this.webhookPath = value;
    }

    public String getDefaultProcessor() {
        return defaultProcessor;
    }

    public void setDefaultProcessor(String defaultProcessor) {
        this.defaultProcessor = defaultProcessor;
    }

    public Metrics getMetrics() {
        return metrics;
    }

    public Checkout getCheckout() {
        return checkout;
    }

    public Stripe getStripe() {
        return stripe;
    }

    /** Fallback redirect URLs for the hosted Checkout and Billing Portal flows. */
    public static class Checkout {

        /** Default success URL when a Checkout call passes none. */
        private String defaultSuccessUrl;

        /** Default cancel URL when a Checkout call passes none. */
        private String defaultCancelUrl;

        /** Default return URL when a Billing Portal call passes none. */
        private String defaultPortalReturnUrl;

        public String getDefaultSuccessUrl() {
            return defaultSuccessUrl;
        }

        public void setDefaultSuccessUrl(String defaultSuccessUrl) {
            this.defaultSuccessUrl = defaultSuccessUrl;
        }

        public String getDefaultCancelUrl() {
            return defaultCancelUrl;
        }

        public void setDefaultCancelUrl(String defaultCancelUrl) {
            this.defaultCancelUrl = defaultCancelUrl;
        }

        public String getDefaultPortalReturnUrl() {
            return defaultPortalReturnUrl;
        }

        public void setDefaultPortalReturnUrl(String defaultPortalReturnUrl) {
            this.defaultPortalReturnUrl = defaultPortalReturnUrl;
        }
    }

    /** Billing-metrics settings. */
    public static class Metrics {

        /** Register the Micrometer billing metrics when Micrometer is on the classpath. */
        private boolean enabled = true;

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }

    /** Stripe adapter settings. */
    public static class Stripe {

        /** Whether the Stripe processor is wired when {@code pay-stripe} is on the classpath. */
        private boolean enabled = true;

        /** Secret API key ({@code sk_live_…} / {@code sk_test_…}). Required when {@link #enabled}. */
        private String apiKey;

        /** Endpoint signing secret ({@code whsec_…}). Required when the webhook endpoint is enabled. */
        private String webhookSecret;

        /** TCP connect timeout for Stripe API calls. */
        private Duration connectTimeout = Duration.ofSeconds(5);

        /** Socket read timeout for Stripe API calls. */
        private Duration readTimeout = Duration.ofSeconds(10);

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }

        public String getApiKey() {
            return apiKey;
        }

        public void setApiKey(String apiKey) {
            this.apiKey = apiKey;
        }

        public String getWebhookSecret() {
            return webhookSecret;
        }

        public void setWebhookSecret(String webhookSecret) {
            this.webhookSecret = webhookSecret;
        }

        public Duration getConnectTimeout() {
            return connectTimeout;
        }

        public void setConnectTimeout(Duration connectTimeout) {
            this.connectTimeout = connectTimeout;
        }

        public Duration getReadTimeout() {
            return readTimeout;
        }

        public void setReadTimeout(Duration readTimeout) {
            this.readTimeout = readTimeout;
        }
    }
}
