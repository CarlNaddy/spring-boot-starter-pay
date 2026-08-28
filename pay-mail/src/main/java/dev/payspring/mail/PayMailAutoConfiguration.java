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

/**
 * Wires {@code pay-mail}: a {@link PayMailTemplates} bean (HTML-capable when a
 * Thymeleaf engine is on the classpath) and a {@link PayEmailSender} —
 * {@link SmtpPayEmailSender} when {@code spring.mail.host} is set and a
 * {@code JavaMailSender} bean exists, otherwise {@link LoggingPayEmailSender}.
 * Both are {@code @ConditionalOnMissingBean}, so a host-declared
 * {@code PayEmailSender} replaces them.
 *
 * <p>{@code pay-mail} depends on {@code spring-boot-autoconfigure}, Spring's mail
 * support and Thymeleaf as {@code compileOnly}, so none of them land on a
 * consumer's compile classpath. Every reference to an optional library is
 * confined to a nested {@code @Configuration} guarded by a string-based
 * {@code @ConditionalOnClass}/{@code @ConditionalOnMissingClass}, so this
 * auto-configuration also loads and runs in an app that has neither a mail
 * sender nor a template engine.</p>
 */
@AutoConfiguration
public class PayMailAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(PayMailAutoConfiguration.class);
    private static final String JAVA_MAIL_SENDER = "org.springframework.mail.javamail.JavaMailSender";
    private static final String THYMELEAF_ENGINE = "org.thymeleaf.ITemplateEngine";

    static String resolveFrom(Environment environment) {
        return environment.getProperty("pay.mail.from", environment.getProperty("spring.mail.username"));
    }

    static PayEmailSender logging() {
        log.info("pay-mail: no usable spring.mail.* configuration — using LoggingPayEmailSender (dev default). "
                + "Configure spring.mail.* to send real email.");
        return new LoggingPayEmailSender();
    }

    // --- email sender -------------------------------------------------------

    /** SMTP when Spring's mail support is on the classpath; falls back to logging. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = JAVA_MAIL_SENDER)
    static class MailSenderConfiguration {

        @Bean
        @ConditionalOnMissingBean(PayEmailSender.class)
        PayEmailSender payEmailSender(Environment environment,
                ObjectProvider<org.springframework.mail.javamail.JavaMailSender> mailSender) {
            String host = environment.getProperty("spring.mail.host");
            org.springframework.mail.javamail.JavaMailSender sender = mailSender.getIfAvailable();
            if (host != null && !host.isBlank() && sender != null) {
                log.debug("pay-mail: using SmtpPayEmailSender (spring.mail.host={})", host);
                return new SmtpPayEmailSender(sender, resolveFrom(environment));
            }
            return logging();
        }
    }

    /** No mail support on the classpath at all — logging only. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnMissingClass(JAVA_MAIL_SENDER)
    static class NoMailSenderConfiguration {

        @Bean
        @ConditionalOnMissingBean(PayEmailSender.class)
        PayEmailSender payEmailSender() {
            return logging();
        }
    }

    // --- template rendering ---------------------------------------------

    /** HTML rendering when Thymeleaf is present. */
    @Configuration(proxyBeanMethods = false)
    @ConditionalOnClass(name = THYMELEAF_ENGINE)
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
    @ConditionalOnMissingClass(THYMELEAF_ENGINE)
    static class TextTemplateRendering {

        @Bean
        @ConditionalOnMissingBean
        PayMailTemplates payMailTemplates() {
            return new PayMailTemplates();
        }
    }
}
