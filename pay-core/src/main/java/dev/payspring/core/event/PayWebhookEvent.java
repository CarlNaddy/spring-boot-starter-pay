package dev.payspring.core.event;

import java.time.Instant;
import java.util.Map;

/**
 * A processor-agnostic representation of an inbound webhook, after signature
 * verification and parsing by the specific {@code PaymentProcessor} adapter.
 *
 * <p>{@code type} follows a normalized vocabulary (see {@link Type}) rather than
 * each processor's own event name strings, so app code listening to
 * {@link PaySubscriptionEvent} etc. never has to know whether the event
 * originated from Stripe's {@code customer.subscription.deleted} or Paddle's
 * {@code subscription_cancelled}.</p>
 */
public record PayWebhookEvent(
        String processor,
        String processorEventId,
        Type type,
        Instant occurredAt,
        Map<String, Object> rawData
) {
    public enum Type {
        CHARGE_SUCCEEDED,
        CHARGE_FAILED,
        CHARGE_REFUNDED,
        SUBSCRIPTION_CREATED,
        SUBSCRIPTION_UPDATED,
        SUBSCRIPTION_CANCELED,
        SUBSCRIPTION_TRIAL_WILL_END,
        PAYMENT_METHOD_UPDATED,
        UNKNOWN
    }
}
