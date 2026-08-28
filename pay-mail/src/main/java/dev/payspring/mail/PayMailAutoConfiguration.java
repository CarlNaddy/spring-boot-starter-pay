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
package dev.payspring.mail;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingClass;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;
import org.springframework.mail.javamail.JavaMailSender;

/**
 * Wires {@code pay-mail}: a {@link PayMailTemplates} bean (HTML-capable when a
 * Thymeleaf engine is on the classpath) and a {@link PayEmailSender} —
 * {@link SmtpPayEmailSender} when {@code spring.mail.host} is set and a
 * {@link JavaMailSender} bean exists, otherwise {@link LoggingPayEmailSender}.
 * Both are {@code @ConditionalOnMissingBean}, so a host-declared
 * {@code PayEmailSender} replaces them.
 *
 * <p>This class is the only Spring-Boot-aware type in {@code pay-mail}; the module
 * depends on {@code spring-boot-autoconfigure}, Spring's mail support and
 * Thymeleaf as {@code compileOnly} so none of them land on a consumer's
 * ({@code pay-auth}'s) compile classpath. The Thymeleaf reference is confined to
 * {@link ThymeleafTemplateRendering}, guarded by a string-based
 * {@code @ConditionalOnClass}, so the module runs fine with no template engine.</p>
 */
@AutoConfiguration
public class PayMailAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(PayMailAutoConfiguration.class);

    @Bean
    @ConditionalOnMissingBean(PayEmailSender.class)
    public PayEmailSender payEmailSender(Environment environment,
            ObjectProvider<JavaMailSender> mailSender) {
        String host = environment.getProperty("spring.mail.host");
        JavaMailSender sender = mailSender.getIfAvailable();
        if (host != null && !host.isBlank() && sender != null) {
            String from = environment.getProperty("pay.mail.from",
                    environment.getProperty("spring.mail.username"));
            log.debug("pay-mail: using SmtpPayEmailSender (spring.mail.host={})", host);
            return new SmtpPayEmailSender(sender, from);
        }
        log.info("pay-mail: no spring.mail.host configured — using LoggingPayEmailSender (dev default). "
                + "Configure spring.mail.* to send real email.");
        return new LoggingPayEmailSender();
    }

    /** HTML rendering when Thymeleaf is present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = "org.thymeleaf.ITemplateEngine")
    static class ThymeleafTemplateRendering {

        @Bean
        @ConditionalOnMissingBean
        PayMailTemplates payMailTemplates(ObjectProvider<org.thymeleaf.ITemplateEngine> templateEngine) {
            org.thymeleaf.ITemplateEngine engine = templateEngine.getIfAvailable();
            return engine == null
                    ? new PayMailTemplates()
                    : new PayMailTemplates(new ThymeleafHtmlBodyRenderer(engine));
        }
    }

    /** Text-only rendering when Thymeleaf is absent. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass("org.thymeleaf.ITemplateEngine")
    static class TextTemplateRendering {

        @Bean
        @ConditionalOnMissingBean
        PayMailTemplates payMailTemplates() {
            return new PayMailTemplates();
        }
    }
}
