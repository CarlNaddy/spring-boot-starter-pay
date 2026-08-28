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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import dev.payspring.auth.AuthFixtures;
import dev.payspring.auth.event.PayUserRegisteredEvent;
import dev.payspring.auth.model.PayOAuthIdentity;
import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayOAuthIdentityRepository;
import dev.payspring.auth.repository.PayUserRepository;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.oauth2.client.registration.ClientRegistration;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.OAuth2AccessToken;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

class PayOAuthTest {

    private final PayUserRepository users = mock(PayUserRepository.class);
    private final PayOAuthIdentityRepository identities = mock(PayOAuthIdentityRepository.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private PayOAuthLinker linker;

    @BeforeEach
    void setUp() {
        linker = new PayOAuthLinker(users, identities, events);
        when(users.save(any())).thenAnswer(i -> i.getArgument(0));
        when(identities.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    // --- linker ------------------------------------------------------

    @Test
    void returningUserIsMatchedByProviderAndSubjectWithNoNewEvent() {
        PayUser existing = AuthFixtures.user("ada@example.com", "hash");
        when(identities.findByProviderAndProviderUserId("google", "sub-1"))
                .thenReturn(Optional.of(new PayOAuthIdentity(existing, "google", "sub-1", "ada@example.com")));

        PayUser result = linker.linkOrCreate("google", "sub-1", "ada@example.com", true);

        assertThat(result).isSameAs(existing);
        verify(events, never()).publishEvent(any());
        verify(identities, never()).save(any());
    }

    @Test
    void verifiedProviderEmailLinksToAnExistingLocalAccount() {
        PayUser existing = AuthFixtures.user("ada@example.com", "hash");
        when(identities.findByProviderAndProviderUserId(any(), any())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(existing));

        PayUser result = linker.linkOrCreate("google", "sub-2", "ada@example.com", true);

        assertThat(result).isSameAs(existing);
        verify(identities).save(any(PayOAuthIdentity.class));
        verify(events, never()).publishEvent(any());
    }

    @Test
    void unverifiedProviderEmailCreatesASeparateAccountInstead() {
        PayUser existing = AuthFixtures.user("ada@example.com", "hash");
        when(identities.findByProviderAndProviderUserId(any(), any())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase("ada@example.com")).thenReturn(Optional.of(existing));

        PayUser result = linker.linkOrCreate("github", "sub-3", "ada@example.com", false);

        assertThat(result).isNotSameAs(existing);
        assertThat(result.isEmailVerified()).isTrue();
        verify(events).publishEvent(any(PayUserRegisteredEvent.class));
    }

    // --- OAuth2 service (GitHub email fallback) -------------------

    private static ClientRegistration github() {
        return ClientRegistration.withRegistrationId("github")
                .clientId("id").clientAuthenticationMethod(
                        org.springframework.security.oauth2.core.ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                .authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost/login/oauth2/code/github")
                .authorizationUri("https://github.com/login/oauth/authorize")
                .tokenUri("https://github.com/login/oauth/access_token")
                .userInfoUri("https://api.github.com/user")
                .userNameAttributeName("id")
                .build();
    }

    private static OAuth2UserRequest request() {
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER,
                "gho_token", null, null);
        return new OAuth2UserRequest(github(), token);
    }

    @Test
    void gitHubEmailIsFetchedFromTheEmailsEndpointWhenAbsentFromUserinfo() {
        when(identities.findByProviderAndProviderUserId(any(), any())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers
                        .requestTo("https://api.github.com/user/emails"))
                .andExpect(org.springframework.test.web.client.match.MockRestRequestMatchers
                        .header("Authorization", "Bearer gho_token"))
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
                        .withSuccess("[{\"email\":\"ada@users.noreply.github.com\",\"primary\":true,"
                                        + "\"verified\":true}]",
                                org.springframework.http.MediaType.APPLICATION_JSON));

        PayOAuth2UserService service = new PayOAuth2UserService(linker, builder.build());
        OAuth2User user = new DefaultOAuth2User(java.util.Set.of(), Map.of("id", "gh-1"), "id");

        service.link(user, request());

        server.verify();
        verify(events).publishEvent(any(PayUserRegisteredEvent.class));
    }

    @Test
    void noEmailAnywhereRaisesAnOAuth2AuthenticationException() {
        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        server.expect(org.springframework.test.web.client.match.MockRestRequestMatchers.anything())
                .andRespond(org.springframework.test.web.client.response.MockRestResponseCreators
                        .withSuccess("[]", org.springframework.http.MediaType.APPLICATION_JSON));

        PayOAuth2UserService service = new PayOAuth2UserService(linker, builder.build());
        OAuth2User user = new DefaultOAuth2User(java.util.Set.of(), Map.of("id", "gh-2"), "id");

        assertThatExceptionOfType(OAuth2AuthenticationException.class)
                .isThrownBy(() -> service.link(user, request()));
    }

    @Test
    void userinfoEmailWithVerifiedClaimSkipsTheEmailEndpoint() {
        when(identities.findByProviderAndProviderUserId(any(), any())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());

        RestClient.Builder builder = RestClient.builder();
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        // No request expected — if link() calls the endpoint the test fails on verify().

        PayOAuth2UserService service = new PayOAuth2UserService(linker, builder.build());
        OAuth2User user = new DefaultOAuth2User(java.util.Set.of(),
                Map.of("id", "gh-9", "email", "dev@example.com", "email_verified", true), "id");

        service.link(user, request());

        server.verify();
        verify(events).publishEvent(any(PayUserRegisteredEvent.class));
    }

    @Test
    void nonGitHubProviderWithoutAnEmailFailsWithoutCallingAnyEndpoint() {
        PayOAuth2UserService service = new PayOAuth2UserService(linker);
        OAuth2User user = new DefaultOAuth2User(java.util.Set.of(), Map.of("id", "x-1"), "id");
        OAuth2AccessToken token = new OAuth2AccessToken(OAuth2AccessToken.TokenType.BEARER, "t", null, null);
        ClientRegistration other = ClientRegistration.withRegistrationId("gitlab")
                .clientId("id").authorizationGrantType(AuthorizationGrantType.AUTHORIZATION_CODE)
                .redirectUri("http://localhost/cb")
                .authorizationUri("https://gitlab.example/authorize")
                .tokenUri("https://gitlab.example/token")
                .userInfoUri("https://gitlab.example/user").userNameAttributeName("id").build();

        assertThatExceptionOfType(OAuth2AuthenticationException.class)
                .isThrownBy(() -> service.link(user, new OAuth2UserRequest(other, token)));
    }

    @Test
    void oidcServiceLinksUsingTheEmailVerifiedClaim() {
        PayOidcUserService service = new PayOidcUserService(linker);
        when(identities.findByProviderAndProviderUserId(any(), any())).thenReturn(Optional.empty());
        when(users.findByEmailIgnoreCase(any())).thenReturn(Optional.empty());

        org.springframework.security.oauth2.core.oidc.OidcIdToken idToken =
                org.springframework.security.oauth2.core.oidc.OidcIdToken.withTokenValue("id-token")
                        .subject("google-sub").claim("email", "ada@example.com")
                        .claim("email_verified", true).build();
        org.springframework.security.oauth2.core.oidc.user.OidcUser oidcUser =
                new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(java.util.Set.of(), idToken);

        service.link(oidcUser, "google");

        verify(events).publishEvent(any(PayUserRegisteredEvent.class));
    }
}
