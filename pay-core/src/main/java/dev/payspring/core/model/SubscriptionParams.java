package dev.payspring.core.model;

public record SubscriptionParams(
        String name,
        String priceId,
        Integer trialDays,
        String paymentMethodId
) {}
