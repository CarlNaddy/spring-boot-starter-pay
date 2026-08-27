package dev.payspring.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

@ConfigurationProperties(prefix = "pay")
public class PayProperties {

    /** Whether to auto-register the default /pay/webhooks/{processor} endpoint. */
    private boolean autoWebhookEndpoint = true;

    /** Base path the webhook controller is mounted under. */
    private String webhookPath = "/pay/webhooks";

    @NestedConfigurationProperty
    private final Stripe stripe = new Stripe();

    public boolean isAutoWebhookEndpoint() { return autoWebhookEndpoint; }
    public void setAutoWebhookEndpoint(boolean value) { this.autoWebhookEndpoint = value; }
    public String getWebhookPath() { return webhookPath; }
    public void setWebhookPath(String value) { this.webhookPath = value; }
    public Stripe getStripe() { return stripe; }

    public static class Stripe {
        private String apiKey;
        private String webhookSecret;
        private boolean enabled = true;

        public String getApiKey() { return apiKey; }
        public void setApiKey(String apiKey) { this.apiKey = apiKey; }
        public String getWebhookSecret() { return webhookSecret; }
        public void setWebhookSecret(String webhookSecret) { this.webhookSecret = webhookSecret; }
        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
    }
}
