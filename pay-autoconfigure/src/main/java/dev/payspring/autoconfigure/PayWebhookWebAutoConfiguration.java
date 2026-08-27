package dev.payspring.autoconfigure;

import dev.payspring.autoconfigure.web.PayWebhookController;
import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.processor.PaymentProcessor;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.web.servlet.WebMvcAutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigureAfter;
import org.springframework.context.annotation.Bean;

@AutoConfiguration(after = {PayStripeAutoConfiguration.class})
@AutoConfigureAfter(WebMvcAutoConfiguration.class)
@ConditionalOnProperty(prefix = "pay", name = "auto-webhook-endpoint", havingValue = "true", matchIfMissing = true)
@ConditionalOnBean(PaymentProcessor.class)
public class PayWebhookWebAutoConfiguration {

    @Bean
    public PayWebhookController payWebhookController(PaymentProcessor processor,
                                                        PayEventDispatcher dispatcher,
                                                        PayProperties properties) {
        return new PayWebhookController(processor, dispatcher, properties.getWebhookPath());
    }
}
