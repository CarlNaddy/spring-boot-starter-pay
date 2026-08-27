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

import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

/**
 * Root autoconfiguration for the payments module. Component scanning does not
 * reach into {@code dev.payspring.core}, since that package lives outside the
 * host application's base package — so beans from pay-core are declared
 * explicitly here rather than relying on {@code @Service}/{@code @Component}.
 */
@AutoConfiguration
@EnableConfigurationProperties(PayProperties.class)
@EntityScan("dev.payspring.core.model")
@EnableJpaRepositories("dev.payspring.core.repository")
@Import({PayStripeAutoConfiguration.class, PayWebhookWebAutoConfiguration.class})
public class PayAutoConfiguration {

    @Bean
    public PayEventDispatcher payEventDispatcher(PayChargeRepository chargeRepository,
                                                   PaySubscriptionRepository subscriptionRepository,
                                                   ApplicationEventPublisher publisher) {
        return new PayEventDispatcher(chargeRepository, subscriptionRepository, publisher);
    }
}
