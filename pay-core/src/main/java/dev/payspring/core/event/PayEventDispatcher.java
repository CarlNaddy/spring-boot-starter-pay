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
package dev.payspring.core.event;

import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * Takes a normalized {@link PayWebhookEvent} (already verified + parsed by the
 * processor-specific adapter), looks up the matching local entity, and republishes
 * it as a Spring {@link org.springframework.context.ApplicationEvent} so host
 * application code can react without knowing anything about webhooks or processors.
 *
 * <p>Registered as a bean explicitly by {@code PayAutoConfiguration} rather than
 * via component scanning — see that class for why.</p>
 */
public class PayEventDispatcher {

    private static final Logger log = LoggerFactory.getLogger(PayEventDispatcher.class);

    private final PayChargeRepository chargeRepository;
    private final PaySubscriptionRepository subscriptionRepository;
    private final ApplicationEventPublisher publisher;

    public PayEventDispatcher(PayChargeRepository chargeRepository,
                               PaySubscriptionRepository subscriptionRepository,
                               ApplicationEventPublisher publisher) {
        this.chargeRepository = chargeRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.publisher = publisher;
    }

    @Transactional
    public void dispatch(PayWebhookEvent event) {
        switch (event.type()) {
            case CHARGE_SUCCEEDED, CHARGE_FAILED, CHARGE_REFUNDED -> dispatchCharge(event);
            case SUBSCRIPTION_CREATED, SUBSCRIPTION_UPDATED, SUBSCRIPTION_CANCELED,
                 SUBSCRIPTION_TRIAL_WILL_END -> dispatchSubscription(event);
            default -> log.debug("Ignoring unhandled webhook event type from {}: {}",
                    event.processor(), event.rawData());
        }
    }

    private void dispatchCharge(PayWebhookEvent event) {
        String processorId = String.valueOf(event.rawData().get("chargeId"));
        chargeRepository.findByProcessorId(processorId).ifPresentOrElse(
                charge -> publisher.publishEvent(new PayChargeEvent(this, charge, event.type())),
                () -> log.warn("Received {} webhook for unknown charge {}", event.type(), processorId)
        );
    }

    private void dispatchSubscription(PayWebhookEvent event) {
        String processorId = String.valueOf(event.rawData().get("subscriptionId"));
        subscriptionRepository.findByProcessorId(processorId).ifPresentOrElse(
                subscription -> publisher.publishEvent(new PaySubscriptionEvent(this, subscription, event.type())),
                () -> log.warn("Received {} webhook for unknown subscription {}", event.type(), processorId)
        );
    }
}
