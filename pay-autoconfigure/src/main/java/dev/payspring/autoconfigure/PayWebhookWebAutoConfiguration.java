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
