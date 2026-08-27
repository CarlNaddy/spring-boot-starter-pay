package dev.payspring.core.event;

import dev.payspring.core.model.PaySubscription;
import org.springframework.context.ApplicationEvent;

/** Published on subscription created/updated/canceled/trial-will-end. */
public class PaySubscriptionEvent extends ApplicationEvent {

    private final PaySubscription subscription;
    private final PayWebhookEvent.Type type;

    public PaySubscriptionEvent(Object source, PaySubscription subscription, PayWebhookEvent.Type type) {
        super(source);
        this.subscription = subscription;
        this.type = type;
    }

    public PaySubscription subscription() { return subscription; }
    public PayWebhookEvent.Type type() { return type; }
}
