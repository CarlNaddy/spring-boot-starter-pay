package dev.payspring.auth.event;

import org.springframework.context.ApplicationEvent;

import java.util.UUID;

/**
 * Published after a new {@code PayUser} is committed to the database, whether
 * they registered with a password or via OAuth2. {@code pay-auth} has no
 * dependency on {@code pay-core} -- this event is how {@code pay-auth-autoconfigure}'s
 * optional bridge bean (see {@code PayCustomerBridgeAutoConfiguration}) finds out
 * a new user exists without either module depending on the other's classes.
 */
public class PayUserRegisteredEvent extends ApplicationEvent {

    private final UUID userId;
    private final String email;

    public PayUserRegisteredEvent(Object source, UUID userId, String email) {
        super(source);
        this.userId = userId;
        this.email = email;
    }

    public UUID userId() { return userId; }
    public String email() { return email; }
}
