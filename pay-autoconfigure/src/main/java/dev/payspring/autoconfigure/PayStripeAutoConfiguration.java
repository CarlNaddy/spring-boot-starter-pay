package dev.payspring.autoconfigure;

import com.stripe.model.Event;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.stripe.StripeProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;

/**
 * Activates only when {@code stripe-java} is on the classpath (pull in the
 * {@code pay-stripe} module) and {@code pay.stripe.enabled} is not explicitly
 * set to false. If the app also has Paddle/Braintree adapters on the classpath,
 * each contributes its own sibling autoconfiguration the same way — the app
 * picks its processor by which starter it depends on, not by config flags alone.
 */
@AutoConfiguration
@ConditionalOnClass(Event.class)
@ConditionalOnProperty(prefix = "pay.stripe", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PayStripeAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(PaymentProcessor.class)
    public PaymentProcessor stripePaymentProcessor(PayProperties properties,
                                                     PayCustomerRepository customerRepository) {
        PayProperties.Stripe stripe = properties.getStripe();
        if (stripe.getApiKey() == null) {
            throw new IllegalStateException(
                    "pay.stripe.api-key is required when pay-stripe is on the classpath. " +
                    "Set it in application.yml or disable with pay.stripe.enabled=false.");
        }
        return new StripeProcessor(stripe.getApiKey(), stripe.getWebhookSecret(), customerRepository);
    }
}
