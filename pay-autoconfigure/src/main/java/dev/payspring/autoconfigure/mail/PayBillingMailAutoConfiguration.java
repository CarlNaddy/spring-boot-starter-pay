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
package dev.payspring.autoconfigure.mail;

import dev.payspring.autoconfigure.PayAutoConfiguration;
import dev.payspring.mail.PayEmailSender;
import dev.payspring.mail.PayMailAutoConfiguration;
import dev.payspring.mail.PayMailTemplates;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

/**
 * Wires the billing-email listeners when a {@link PayEmailSender} is available
 * (always, via {@code pay-mail}'s default) and {@code pay.mail.enabled} is not
 * {@code false}.
 */
@AutoConfiguration(after = {PayAutoConfiguration.class, PayMailAutoConfiguration.class})
@EnableConfigurationProperties(PayMailProperties.class)
@ConditionalOnBean(PayEmailSender.class)
@ConditionalOnProperty(prefix = "pay.mail", name = "enabled", havingValue = "true", matchIfMissing = true)
public class PayBillingMailAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public PayBillingRecipientResolver payBillingRecipientResolver() {
        return PayBillingRecipientResolver.customerEmail();
    }

    @Bean
    @ConditionalOnMissingBean
    public PayBillingMailListeners payBillingMailListeners(PayEmailSender sender, PayMailTemplates templates,
            PayMailProperties mailProperties, PayBillingRecipientResolver recipients,
            @Value("${pay.business-name:}") String businessName) {
        return new PayBillingMailListeners(sender, templates, mailProperties, recipients, businessName);
    }
}
