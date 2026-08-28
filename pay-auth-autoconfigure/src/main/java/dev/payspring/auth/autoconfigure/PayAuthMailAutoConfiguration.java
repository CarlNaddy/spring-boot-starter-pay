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

import dev.payspring.auth.service.PayAuthMailService;
import dev.payspring.mail.PayEmailSender;
import dev.payspring.mail.PayMailAutoConfiguration;
import dev.payspring.mail.PayMailTemplates;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.context.annotation.Bean;

/**
 * Wires {@link PayAuthMailService} on top of the {@link PayEmailSender} /
 * {@link PayMailTemplates} beans that {@code pay-mail}'s own autoconfiguration
 * contributes. This module never redefines the sender or template beans and adds
 * only the {@code verification} / {@code password-reset} templates (shipped by
 * {@code pay-auth}).
 */
@AutoConfiguration(after = PayMailAutoConfiguration.class)
@ConditionalOnBean(PayEmailSender.class)
public class PayAuthMailAutoConfiguration {

    @Bean
    @ConditionalOnMissingBean
    public PayAuthMailService payAuthMailService(PayEmailSender sender, PayMailTemplates templates,
            PayAuthProperties properties) {
        return new PayAuthMailService(sender, templates, properties.toSettings());
    }
}
