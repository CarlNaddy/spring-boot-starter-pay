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
package dev.payspring.auth.autoconfigure;

import dev.payspring.auth.service.oauth.PayOAuth2UserService;
import dev.payspring.auth.service.oauth.PayOidcUserService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.security.authentication.AuthenticationEventPublisher;
import org.springframework.security.authentication.DefaultAuthenticationEventPublisher;
import org.springframework.security.authentication.LockedException;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;

/**
 * The secure-by-default {@code SecurityFilterChain}: CSRF on for browser flows
 * (cookie repo) and off only for {@code /pay/webhooks/**}; session-fixation
 * protection; form + OAuth2/OIDC login; a generic credentials error that never
 * reveals whether an account exists; and hash-based remember-me, wired only when
 * {@code spring.security.remember-me.key} is set.
 *
 * <p>Backs off entirely if the host app declares its own {@code SecurityFilterChain}
 * or sets {@code pay.auth.auto-security-config=false}.</p>
 */
@AutoConfiguration(after = PayAuthAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "pay.auth", name = "auto-security-config",
        havingValue = "true", matchIfMissing = true)
public class PayAuthSecurityAutoConfiguration {

    private static final String[] PUBLIC_AUTH_PATHS = {
            "/pay/auth/register", "/pay/auth/verify", "/pay/auth/verify/resend",
            "/pay/auth/password-reset/**", "/pay/auth/login"
    };

    /** So {@link dev.payspring.auth.service.PayLoginAttemptService} receives auth events. */
    @Bean
    @ConditionalOnMissingBean
    public AuthenticationEventPublisher authenticationEventPublisher(
            org.springframework.context.ApplicationEventPublisher delegate) {
        return new DefaultAuthenticationEventPublisher(delegate);
    }

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain payDefaultSecurityFilterChain(HttpSecurity http, Environment environment,
            PayAuthProperties properties, PayOAuth2UserService oauth2UserService,
            PayOidcUserService oidcUserService,
            ObjectProvider<org.springframework.security.oauth2.client.registration.ClientRegistrationRepository>
                    clientRegistrations) throws Exception {

        String[] publicPaths = properties.getPublicPaths().toArray(new String[0]);

        http
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/pay/webhooks/**").permitAll()
                        .requestMatchers(PUBLIC_AUTH_PATHS).permitAll()
                        .requestMatchers(publicPaths).permitAll()
                        .anyRequest().authenticated())
                .csrf(csrf -> {
                    CsrfTokenRequestAttributeHandler handler = new CsrfTokenRequestAttributeHandler();
                    csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                            .csrfTokenRequestHandler(handler)
                            .ignoringRequestMatchers("/pay/webhooks/**");
                })
                .sessionManagement(session -> session
                        .sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED)
                        .sessionFixation().changeSessionId())
                .formLogin(form -> form
                        .loginProcessingUrl("/pay/auth/login")
                        .failureHandler(genericFailureHandler())
                        .permitAll())
                .logout(logout -> logout
                        .logoutUrl("/pay/auth/logout")
                        .invalidateHttpSession(true)
                        .deleteCookies("JSESSIONID")
                        .logoutSuccessHandler((req, res, auth) -> res.setStatus(HttpServletResponse.SC_NO_CONTENT)));

        // oauth2Login needs a ClientRegistrationRepository — only wire it when the
        // host app has configured at least one spring.security.oauth2.client.registration.*
        if (clientRegistrations.getIfAvailable() != null) {
            http.oauth2Login(oauth2 -> oauth2.userInfoEndpoint(userInfo -> userInfo
                    .userService(oauth2UserService)
                    .oidcUserService(oidcUserService)));
        }

        String rememberMeKey = environment.getProperty("spring.security.remember-me.key");
        if (rememberMeKey != null && !rememberMeKey.isBlank()) {
            http.rememberMe(rm -> rm.key(rememberMeKey)); // hash-based, no persistent-token table
        }

        return http.build();
    }

    /** Never say "no such account" — only "invalid email or password" / "temporarily locked". */
    private static SimpleUrlAuthenticationFailureHandler genericFailureHandler() {
        return new SimpleUrlAuthenticationFailureHandler() {
            @Override
            public void onAuthenticationFailure(jakarta.servlet.http.HttpServletRequest request,
                    HttpServletResponse response,
                    org.springframework.security.core.AuthenticationException exception)
                    throws java.io.IOException {
                boolean locked = exception instanceof LockedException;
                response.sendError(HttpServletResponse.SC_UNAUTHORIZED,
                        locked ? "Account temporarily locked" : "Invalid email or password");
            }
        };
    }
}
