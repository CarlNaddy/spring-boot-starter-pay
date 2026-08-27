package dev.payspring.core.model;

public record CustomerParams(
        String ownerType,
        String ownerId,
        String email,
        String name
) {}
