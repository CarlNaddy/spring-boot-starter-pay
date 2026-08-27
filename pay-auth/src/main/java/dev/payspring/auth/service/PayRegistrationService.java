package dev.payspring.auth.service;

import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

public class PayRegistrationService {

    private final PayUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final ApplicationEventPublisher eventPublisher;

    public PayRegistrationService(PayUserRepository userRepository,
                                   PasswordEncoder passwordEncoder,
                                   ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public PayUser register(String email, String rawPassword) {
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new EmailAlreadyRegisteredException(email);
        }
        PayUser user = new PayUser(email, passwordEncoder.encode(rawPassword));
        // MVP default: unverified until an email-confirmation flow marks it true.
        // Wire your own mailer + confirmation token endpoint; this starter
        // deliberately doesn't ship an email provider integration.
        user = userRepository.save(user);
        eventPublisher.publishEvent(new PayUserRegisteredEvent(this, user.getId(), user.getEmail()));
        return user;
    }

    public static class EmailAlreadyRegisteredException extends RuntimeException {
        public EmailAlreadyRegisteredException(String email) {
            super("An account with email " + email + " already exists");
        }
    }
}
