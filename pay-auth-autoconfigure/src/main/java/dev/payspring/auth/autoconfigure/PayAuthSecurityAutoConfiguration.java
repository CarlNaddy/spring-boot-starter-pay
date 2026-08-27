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

import dev.payspring.auth.service.PayOAuth2UserService;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;

/**
 * Ships a default {@link SecurityFilterChain} so a fresh app gets working
 * form login + OAuth2 login with zero config beyond {@code application.yml}
 * client registrations. This is exactly the kind of "sane defaults" Devise
 * provides in Rails — and exactly the kind of bean an app should feel free
 * to override wholesale by defining its own {@code SecurityFilterChain} bean,
 * which will win via {@code @ConditionalOnMissingBean}.
 *
 * <p>Set {@code pay.auth.auto-security-config=false} to skip this entirely and
 * hand-roll your own chain while still using the beans from
 * {@link PayAuthAutoConfiguration} (UserDetailsService, OAuth2UserService, etc).</p>
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "pay.auth", name = "auto-security-config", havingValue = "true", matchIfMissing = true)
public class PayAuthSecurityAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean(SecurityFilterChain.class)
    public SecurityFilterChain payDefaultSecurityFilterChain(HttpSecurity http,
                                                                PayAuthProperties properties,
                                                                PayOAuth2UserService oAuth2UserService) throws Exception {
        String[] publicPaths = properties.getPublicPaths().toArray(new String[0]);

        http
            .authorizeHttpRequests(authorize -> authorize
                    // Webhook endpoints must always be reachable by the payment
                    // provider without a session — never gate these behind login.
                    .requestMatchers("/pay/webhooks/**").permitAll()
                    .requestMatchers(publicPaths).permitAll()
                    .anyRequest().authenticated())
            .formLogin(form -> form
                    .loginProcessingUrl("/pay/auth/login")
                    .permitAll())
            .oauth2Login(oauth2 -> oauth2
                    .userInfoEndpoint(userInfo -> userInfo.userService(oAuth2UserService)))
            .csrf(csrf -> csrf
                    // Webhooks arrive with no CSRF token by nature (server-to-server call).
                    .ignoringRequestMatchers("/pay/webhooks/**")
                    .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse()));

        return http.build();
    }
}
