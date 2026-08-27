package dev.payspring.core.event;

import dev.payspring.core.model.PayCharge;
import org.springframework.context.ApplicationEvent;

/**
 * Published whenever a charge changes state (succeeded, failed, refunded).
 * Listen with a plain {@code @EventListener} or {@code @TransactionalEventListener}
 * in your application code:
 *
 * <pre>{@code
 * @EventListener
 * void onCharge(PayChargeEvent event) {
 *     if (event.type() == PayWebhookEvent.Type.CHARGE_SUCCEEDED) { ... }
 * }
 * }</pre>
 */
public class PayChargeEvent extends ApplicationEvent {

    private final PayCharge charge;
    private final PayWebhookEvent.Type type;

    public PayChargeEvent(Object source, PayCharge charge, PayWebhookEvent.Type type) {
        super(source);
        this.charge = charge;
        this.type = type;
    }

    public PayCharge charge() { return charge; }
    public PayWebhookEvent.Type type() { return type; }
}
