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

import java.util.List;
import java.util.Map;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClient;

/**
 * Plain-OAuth2 login (GitHub and similar). Takes {@code email} /
 * {@code email_verified} from userinfo when present; for GitHub, whose userinfo
 * often omits the email, it calls {@code GET /user/emails} with the access token
 * to obtain the verified primary address. If no verified email can be obtained it
 * raises {@link OAuth2AuthenticationException}. Linking / provisioning is
 * delegated to {@link PayOAuthLinker}.
 */
public class PayOAuth2UserService extends DefaultOAuth2UserService {

    private static final String GITHUB = "github";
    private static final String GITHUB_EMAILS_URI = "https://api.github.com/user/emails";
    private static final ParameterizedTypeReference<List<Map<String, Object>>> EMAIL_LIST =
            new ParameterizedTypeReference<>() {
            };

    private final PayOAuthLinker linker;
    private final RestClient restClient;

    public PayOAuth2UserService(PayOAuthLinker linker) {
        this(linker, RestClient.create());
    }

    public PayOAuth2UserService(PayOAuthLinker linker, RestClient restClient) {
        this.linker = linker;
        this.restClient = restClient;
    }

    @Override
    @Transactional
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User user = super.loadUser(userRequest);
        link(user, userRequest);
        return user;
    }

    /** Link/provision from an already-loaded OAuth2 user. Package-private for testing. */
    void link(OAuth2User user, OAuth2UserRequest userRequest) {
        String provider = userRequest.getClientRegistration().getRegistrationId();
        String subject = user.getName();

        String email = user.getAttribute("email");
        boolean emailVerified;
        if (email == null || email.isBlank()) {
            ProviderEmail primary = fetchVerifiedPrimaryEmail(provider, userRequest);
            if (primary == null) {
                throw new OAuth2AuthenticationException(new OAuth2Error("email_unavailable",
                        "No email address available from " + provider + " — request the 'email' / "
                                + "'user:email' scope for this provider", null));
            }
            email = primary.email();
            emailVerified = primary.verified();
        } else {
            Object verifiedClaim = user.getAttribute("email_verified");
            emailVerified = verifiedClaim != null
                    ? Boolean.parseBoolean(String.valueOf(verifiedClaim))
                    : GITHUB.equals(provider);
        }

        linker.linkOrCreate(provider, subject, email, emailVerified);
    }

    private ProviderEmail fetchVerifiedPrimaryEmail(String provider, OAuth2UserRequest request) {
        if (!GITHUB.equals(provider)) {
            return null;
        }
        List<Map<String, Object>> emails;
        try {
            emails = restClient.get()
                    .uri(GITHUB_EMAILS_URI)
                    .header("Authorization", "Bearer " + request.getAccessToken().getTokenValue())
                    .header("Accept", "application/vnd.github+json")
                    .retrieve()
                    .body(EMAIL_LIST);
        } catch (RuntimeException e) {
            return null;
        }
        if (emails == null) {
            return null;
        }
        return emails.stream()
                .filter(e -> Boolean.TRUE.equals(e.get("primary")) && Boolean.TRUE.equals(e.get("verified")))
                .map(e -> new ProviderEmail(String.valueOf(e.get("email")), true))
                .findFirst()
                .orElse(null);
    }

    private record ProviderEmail(String email, boolean verified) {
    }
}
