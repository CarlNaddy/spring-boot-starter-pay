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

import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.transaction.annotation.Transactional;

/**
 * OIDC login (Google, generic OIDC). Reads {@code sub}, {@code email}, and
 * {@code email_verified} from the ID token / userinfo, links or provisions a
 * {@code PayUser} via {@link PayOAuthLinker}, and returns the framework user
 * object unchanged — the linking is a side effect.
 */
public class PayOidcUserService extends OidcUserService {

    private final PayOAuthLinker linker;

    public PayOidcUserService(PayOAuthLinker linker) {
        this.linker = linker;
    }

    @Override
    @Transactional
    public OidcUser loadUser(OidcUserRequest userRequest) throws OAuth2AuthenticationException {
        OidcUser oidcUser = super.loadUser(userRequest);
        link(oidcUser, userRequest.getClientRegistration().getRegistrationId());
        return oidcUser;
    }

    /** Link/provision from an already-loaded OIDC user. Package-private for testing. */
    void link(OidcUser oidcUser, String provider) {
        boolean emailVerified = Boolean.TRUE.equals(oidcUser.getEmailVerified());
        linker.linkOrCreate(provider, oidcUser.getSubject(), oidcUser.getEmail(), emailVerified);
    }
}
