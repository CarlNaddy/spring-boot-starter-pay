package dev.payspring.core.model;

public record ChargeParams(
        Money amount,
        String description,
        String paymentMethodId,
        boolean offSession
) {}
