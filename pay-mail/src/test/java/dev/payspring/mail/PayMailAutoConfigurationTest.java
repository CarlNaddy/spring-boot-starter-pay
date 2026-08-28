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

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.mail.javamail.JavaMailSender;

class PayMailAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PayMailAutoConfiguration.class));

    @Test
    void loggingSenderIsTheDefaultWithNoSmtp() {
        runner.run(context -> {
            assertThat(context).hasSingleBean(PayEmailSender.class);
            assertThat(context.getBean(PayEmailSender.class)).isInstanceOf(LoggingPayEmailSender.class);
            assertThat(context).hasSingleBean(PayMailTemplates.class);
        });
    }

    @Test
    void smtpSenderIsUsedWhenMailHostAndJavaMailSenderArePresent() {
        runner.withPropertyValues("spring.mail.host=smtp.acme.test")
                .withBean(JavaMailSender.class, () -> mock(JavaMailSender.class))
                .run(context -> assertThat(context.getBean(PayEmailSender.class))
                        .isInstanceOf(SmtpPayEmailSender.class));
    }

    @Test
    void hostProvidedSenderSuppressesBothBuiltIns() {
        PayEmailSender custom = mock(PayEmailSender.class);
        runner.withBean(PayEmailSender.class, () -> custom)
                .run(context -> assertThat(context.getBean(PayEmailSender.class)).isSameAs(custom));
    }
}
