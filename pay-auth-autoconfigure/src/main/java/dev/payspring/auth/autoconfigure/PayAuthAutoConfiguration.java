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

import dev.payspring.auth.repository.PayOAuthIdentityRepository;
import dev.payspring.auth.repository.PayUserRepository;
import dev.payspring.auth.service.PayOAuth2UserService;
import dev.payspring.auth.service.PayRegistrationService;
import dev.payspring.auth.service.PayUserDetailsService;
import dev.payspring.auth.web.PayRegistrationController;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@AutoConfiguration
@EnableConfigurationProperties(PayAuthProperties.class)
@EntityScan("dev.payspring.auth.model")
@EnableJpaRepositories("dev.payspring.auth.repository")
@Import(PayAuthSecurityAutoConfiguration.class)
public class PayAuthAutoConfiguration {

    @Bean
    public PasswordEncoder payPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public PayUserDetailsService payUserDetailsService(PayUserRepository userRepository) {
        return new PayUserDetailsService(userRepository);
    }

    @Bean
    public PayOAuth2UserService payOAuth2UserService(PayUserRepository userRepository,
                                                        PayOAuthIdentityRepository identityRepository,
                                                        ApplicationEventPublisher eventPublisher) {
        return new PayOAuth2UserService(userRepository, identityRepository, eventPublisher);
    }

    @Bean
    public PayRegistrationService payRegistrationService(PayUserRepository userRepository,
                                                            PasswordEncoder passwordEncoder,
                                                            ApplicationEventPublisher eventPublisher) {
        return new PayRegistrationService(userRepository, passwordEncoder, eventPublisher);
    }

    @Bean
    public PayRegistrationController payRegistrationController(PayRegistrationService registrationService) {
        return new PayRegistrationController(registrationService);
    }
}
