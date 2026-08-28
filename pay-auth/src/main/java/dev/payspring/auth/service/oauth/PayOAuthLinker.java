/*
 * Copyright 2026 Carl Naddy
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     https://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package dev.payspring.auth.service.oauth;

import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.auth.model.PayOAuthIdentity;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayOAuthIdentityRepository;
import dev.payspring.auth.repository.PayUserRepository;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

/**
 * The find-or-link logic shared by {@link PayOidcUserService} and
 * {@link PayOAuth2UserService}:
 *
 * <ol>
 *   <li>an existing {@link PayOAuthIdentity} for {@code (provider, subject)} wins;</li>
 *   <li>otherwise, if the provider marks the email <em>verified</em> and a local
 *       account has that address, link to it;</li>
 *   <li>otherwise create a fresh {@link PayUser} ({@code emailVerified = true},
 *       no password) and publish {@link PayUserRegisteredEvent}.</li>
 * </ol>
 *
 * <p>Linking by an <em>unverified</em> provider email is refused — it would let
 * someone take over a local account by registering an unverified matching address
 * with the provider.</p>
 */
public class PayOAuthLinker {

    private static final Logger log = LoggerFactory.getLogger(PayOAuthLinker.class);

    private final PayUserRepository users;
    private final PayOAuthIdentityRepository identities;
    private final ApplicationEventPublisher events;

    public PayOAuthLinker(PayUserRepository users, PayOAuthIdentityRepository identities,
            ApplicationEventPublisher events) {
        this.users = users;
        this.identities = identities;
        this.events = events;
    }

    @Transactional
    public PayUser linkOrCreate(String provider, String subject, String email, boolean emailVerified) {
        Optional<PayUser> byIdentity = identities.findByProviderAndProviderUserId(provider, subject)
                .map(PayOAuthIdentity::getUser);
        if (byIdentity.isPresent()) {
            return byIdentity.get();
        }

        if (email != null && emailVerified) {
            Optional<PayUser> byEmail = users.findByEmailIgnoreCase(email);
            if (byEmail.isPresent()) {
                PayUser user = byEmail.get();
                identities.save(new PayOAuthIdentity(user, provider, subject, email));
                log.debug("Linked {} identity {} to existing user {}", provider, subject, user.getId());
                return user;
            }
        }

        PayUser user = new PayUser(email, null);
        user.setEmailVerified(true);
        user = users.save(user);
        identities.save(new PayOAuthIdentity(user, provider, subject, email));
        events.publishEvent(new PayUserRegisteredEvent(this, user.getId(), user.getEmail()));
        log.debug("Created user {} from {} identity {}", user.getId(), provider, subject);
        return user;
    }
}
