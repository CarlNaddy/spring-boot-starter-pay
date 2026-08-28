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

import dev.payspring.auth.PayAuthSettings;
import dev.payspring.auth.repository.PayOAuthIdentityRepository;
import dev.payspring.auth.repository.PayUserRepository;
import dev.payspring.auth.service.PayAccountService;
import dev.payspring.auth.service.PayAuthMailService;
import dev.payspring.auth.service.PayEmailVerificationService;
import dev.payspring.auth.service.PayLoginAttemptService;
import dev.payspring.auth.service.PayPasswordPolicy;
import dev.payspring.auth.service.PayPasswordResetService;
import dev.payspring.auth.service.PayRegistrationService;
import dev.payspring.auth.service.PayUserDetailsService;
import dev.payspring.auth.service.oauth.PayOAuth2UserService;
import dev.payspring.auth.service.oauth.PayOAuthLinker;
import dev.payspring.auth.service.oauth.PayOidcUserService;
import dev.payspring.auth.token.CommonPasswords;
import dev.payspring.auth.web.PayAuthControllers;
import dev.payspring.auth.web.PayAuthExceptionHandler;
import java.time.Clock;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

/**
 * Wires every {@code pay-auth} service and controller. All beans are
 * {@code @ConditionalOnMissingBean}, so a host app can replace any single one.
 * The {@code SecurityFilterChain} is in {@link PayAuthSecurityAutoConfiguration};
 * {@link PayAuthMailService} in {@link PayAuthMailAutoConfiguration}.
 */
@AutoConfiguration(after = PayAuthMailAutoConfiguration.class)
@EnableConfigurationProperties(PayAuthProperties.class)
@EntityScan("dev.payspring.auth.model")
@EnableJpaRepositories("dev.payspring.auth.repository")
public class PayAuthAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public PayAuthSettings payAuthSettings(PayAuthProperties properties) {
        return properties.toSettings();
    }

    @Bean
    @ConditionalOnMissingBean
    public Clock payAuthClock() {
        return Clock.systemUTC();
    }

    @Bean
    @ConditionalOnMissingBean(PasswordEncoder.class)
    public PasswordEncoder payPasswordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    @ConditionalOnMissingBean
    public CommonPasswords payCommonPasswords() {
        return new CommonPasswords();
    }

    @Bean
    @ConditionalOnMissingBean
    public PayPasswordPolicy payPasswordPolicy(PayAuthSettings settings, CommonPasswords commonPasswords) {
        return new PayPasswordPolicy(settings.minPasswordLength(), commonPasswords);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayUserDetailsService payUserDetailsService(PayUserRepository users, PayAuthSettings settings,
            Clock clock) {
        return new PayUserDetailsService(users, settings, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayRegistrationService payRegistrationService(PayUserRepository users, PayPasswordPolicy policy,
            PasswordEncoder encoder, ApplicationEventPublisher events) {
        return new PayRegistrationService(users, policy, encoder, events);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayEmailVerificationService payEmailVerificationService(PayUserRepository users,
            PayAuthMailService mail, PayAuthSettings settings, Clock clock) {
        return new PayEmailVerificationService(users, mail, settings, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayPasswordResetService payPasswordResetService(PayUserRepository users, PayAuthMailService mail,
            PayPasswordPolicy policy, PasswordEncoder encoder, PayAuthSettings settings, Clock clock) {
        return new PayPasswordResetService(users, mail, policy, encoder, settings, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayLoginAttemptService payLoginAttemptService(PayUserRepository users, PayAuthSettings settings,
            Clock clock) {
        return new PayLoginAttemptService(users, settings, clock);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayAccountService payAccountService(PayUserRepository users, PayPasswordPolicy policy,
            PasswordEncoder encoder) {
        return new PayAccountService(users, policy, encoder);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayOAuthLinker payOAuthLinker(PayUserRepository users, PayOAuthIdentityRepository identities,
            ApplicationEventPublisher events) {
        return new PayOAuthLinker(users, identities, events);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayOidcUserService payOidcUserService(PayOAuthLinker linker) {
        return new PayOidcUserService(linker);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayOAuth2UserService payOAuth2UserService(PayOAuthLinker linker) {
        return new PayOAuth2UserService(linker);
    }

    // --- controllers -----------------------------------------------------

    @Bean
    @ConditionalOnMissingBean
    public PayAuthControllers.RegistrationController payRegistrationController(PayRegistrationService svc) {
        return new PayAuthControllers.RegistrationController(svc);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayAuthControllers.EmailVerificationController payEmailVerificationController(
            PayEmailVerificationService svc, PayAuthSettings settings) {
        return new PayAuthControllers.EmailVerificationController(svc, settings);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayAuthControllers.PasswordResetController payPasswordResetController(PayPasswordResetService svc) {
        return new PayAuthControllers.PasswordResetController(svc);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayAuthControllers.AccountController payAccountController(PayAccountService svc) {
        return new PayAuthControllers.AccountController(svc);
    }

    @Bean
    @ConditionalOnMissingBean
    public PayAuthExceptionHandler payAuthExceptionHandler() {
        return new PayAuthExceptionHandler();
    }
}
