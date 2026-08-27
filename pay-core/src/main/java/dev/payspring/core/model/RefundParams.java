package dev.payspring.core.model;

public record RefundParams(
        Money amount,
        String reason
) {}
