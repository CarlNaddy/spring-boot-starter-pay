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
package dev.payspring.auth.service;

import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.auth.model.PayOAuthIdentity;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayOAuthIdentityRepository;
import dev.payspring.auth.repository.PayUserRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.transaction.annotation.Transactional;

import java.util.Optional;

/**
 * Handles the "social login" half of OAuth2: after Spring Security exchanges
 * the authorization code and fetches the provider's userinfo endpoint, this
 * service finds-or-creates a {@link PayUser} and links a {@link PayOAuthIdentity}
 * to it, then hands back an {@link OAuth2User} Spring Security can build an
 * Authentication from.
 *
 * <p>Matching strategy: look up by (provider, subject) first — that's the
 * durable identity. Fall back to matching an existing account by verified
 * email only if you're comfortable with that trust assumption (some providers
 * don't guarantee email uniqueness/verification; Google and GitHub do mark
 * whether the email is verified in their userinfo response — check that flag
 * before auto-linking in production).</p>
 */
public class PayOAuth2UserService extends DefaultOAuth2UserService {

    private final PayUserRepository userRepository;
    private final PayOAuthIdentityRepository identityRepository;
    private final ApplicationEventPublisher eventPublisher;

    public PayOAuth2UserService(PayUserRepository userRepository,
                                  PayOAuthIdentityRepository identityRepository,
                                  ApplicationEventPublisher eventPublisher) {
        this.userRepository = userRepository;
        this.identityRepository = identityRepository;
        this.eventPublisher = eventPublisher;
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest request) throws OAuth2AuthenticationException {
        OAuth2User oauth2User = super.loadUser(request);

        String provider = request.getClientRegistration().getRegistrationId();
        String subject = oauth2User.getName(); // provider's stable user id ("sub" for OIDC)
        String email = oauth2User.getAttribute("email");

        if (email == null) {
            throw new OAuth2AuthenticationException(
                    "Provider " + provider + " did not return an email address; " +
                    "request the 'email' scope for this provider.");
        }

        // Resolve-or-provision the local account for its side effects (identity
        // linking, user creation + registration event); the consuming app looks
        // the PayUser back up by email in its own SecurityContext usage.
        identityRepository.findByProviderAndProviderUserId(provider, subject)
                .map(PayOAuthIdentity::getUser)
                .or(() -> linkToExistingAccountByEmail(provider, subject, email))
                .orElseGet(() -> createUserWithIdentity(provider, subject, email));

        return oauth2User;
    }

    private Optional<PayUser> linkToExistingAccountByEmail(String provider, String subject, String email) {
        return userRepository.findByEmailIgnoreCase(email).map(existing -> {
            identityRepository.save(new PayOAuthIdentity(existing, provider, subject, email));
            return existing;
        });
    }

    private PayUser createUserWithIdentity(String provider, String subject, String email) {
        PayUser user = new PayUser(email, null); // null password: OAuth2-only account
        user.setEmailVerified(true); // trusting the provider's email verification
        user = userRepository.save(user);
        identityRepository.save(new PayOAuthIdentity(user, provider, subject, email));
        eventPublisher.publishEvent(new PayUserRegisteredEvent(this, user.getId(), user.getEmail()));
        return user;
    }
}
