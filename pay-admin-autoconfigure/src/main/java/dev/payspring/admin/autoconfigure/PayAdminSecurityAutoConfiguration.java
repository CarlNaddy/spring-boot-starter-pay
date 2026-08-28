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
package dev.payspring.admin.autoconfigure;

import java.util.LinkedHashMap;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.DelegatingAuthenticationEntryPoint;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.util.matcher.RequestHeaderRequestMatcher;

/**
 * A path-scoped {@link SecurityFilterChain} for the admin UI. It runs before the
 * host application's own chain ({@code @Order(HIGHEST_PRECEDENCE + 20)}) and
 * claims only {@code ${pay.admin.path}/**} via {@code securityMatcher}, so it
 * composes with — and never overrides — the app's security for other routes.
 *
 * <p>It <em>authorizes</em> (every admin route requires
 * {@code pay.admin.required-authority}, matched with or without a {@code ROLE_}
 * prefix) but does not <em>authenticate</em>: the host app's existing login
 * mechanism still applies. Unauthenticated browser requests are redirected to
 * {@code /login}; XHR requests get {@code 401}.</p>
 *
 * <p>CSRF stays on (cookie repository) with no exemptions — every admin action is
 * a POST form that carries the token.</p>
 *
 * <p>Ordered after {@code pay-auth}'s security auto-configuration (by name, so
 * there is no module dependency) so that {@code pay-auth}'s application-wide
 * default chain — which backs off on any {@code SecurityFilterChain} bean — is
 * registered first and is not suppressed by this path-scoped chain.</p>
 */
@AutoConfiguration(after = PayAdminAutoConfiguration.class,
        afterName = "dev.payspring.auth.autoconfigure.PayAuthSecurityAutoConfiguration")
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnProperty(prefix = "pay.admin", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(PayAdminProperties.class)
public class PayAdminSecurityAutoConfiguration {

    @Bean
    @Order(Ordered.HIGHEST_PRECEDENCE + 20)
    @ConditionalOnMissingBean(name = "payAdminSecurityFilterChain")
    public SecurityFilterChain payAdminSecurityFilterChain(HttpSecurity http, PayAdminProperties properties)
            throws Exception {
        String matcher = properties.getPath() + "/**";
        String configured = properties.getRequiredAuthority();
        String bare = configured.startsWith("ROLE_") ? configured.substring(5) : configured;
        String[] accepted = new java.util.LinkedHashSet<>(
                java.util.List.of(configured, bare, "ROLE_" + bare)).toArray(new String[0]);

        http
                .securityMatcher(matcher)
                .authorizeHttpRequests(auth -> auth
                        .anyRequest().hasAnyAuthority(accepted))
                .csrf(csrf -> csrf.csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse()))
                .exceptionHandling(ex -> ex.authenticationEntryPoint(entryPoint()));

        return http.build();
    }

    /** XHR → {@code 401}; ordinary browser navigation → redirect to {@code /login}. */
    private static DelegatingAuthenticationEntryPoint entryPoint() {
        LinkedHashMap<org.springframework.security.web.util.matcher.RequestMatcher,
                org.springframework.security.web.AuthenticationEntryPoint> map = new LinkedHashMap<>();
        map.put(new RequestHeaderRequestMatcher("X-Requested-With", "XMLHttpRequest"),
                new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED));
        DelegatingAuthenticationEntryPoint entryPoint = new DelegatingAuthenticationEntryPoint(map);
        entryPoint.setDefaultEntryPoint(new LoginUrlAuthenticationEntryPoint("/login"));
        return entryPoint;
    }
}
