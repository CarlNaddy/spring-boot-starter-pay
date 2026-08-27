package io.paystarter.demo;

import dev.payspring.core.event.PayChargeEvent;
import dev.payspring.core.event.PaySubscriptionEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * This is the entire integration surface a consuming app needs to react to
 * billing state changes -- no Stripe SDK types leak in here at all.
 */
@Component
public class BillingEventListener {

    private static final Logger log = LoggerFactory.getLogger(BillingEventListener.class);

    @EventListener
    public void onCharge(PayChargeEvent event) {
        log.info("Charge {} -> {}", event.charge().getProcessorId(), event.type());
        // e.g. send a receipt email, credit account balance, etc.
    }

    @EventListener
    public void onSubscription(PaySubscriptionEvent event) {
        log.info("Subscription {} -> {}", event.subscription().getProcessorId(), event.type());
        // e.g. flip a feature flag, downgrade access on cancellation, etc.
    }
}
