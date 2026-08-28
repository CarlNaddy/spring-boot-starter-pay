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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.LoggerFactory;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;

class PayEmailSendersTest {

    @Test
    void loggingSenderWritesRecipientSubjectAndBodyAtInfo() {
        Logger logger = (Logger) LoggerFactory.getLogger(LoggingPayEmailSender.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        try {
            new LoggingPayEmailSender().send(PayEmail.text("ada@example.com", "Your receipt",
                    "Amount: 12.00 USD\nComplete: https://pay.example/authenticate/abc"));
        } finally {
            logger.detachAppender(appender);
        }

        assertThat(appender.list).anySatisfy(event -> {
            assertThat(event.getLevel()).isEqualTo(Level.INFO);
            String rendered = event.getFormattedMessage();
            assertThat(rendered)
                    .contains("ada@example.com")
                    .contains("Your receipt")
                    .contains("https://pay.example/authenticate/abc");
        });
    }

    @Test
    void smtpSenderUsesSimpleMessageForTextOnly() {
        JavaMailSender mail = mock(JavaMailSender.class);
        new SmtpPayEmailSender(mail, "billing@acme.test")
                .send(PayEmail.text("ada@example.com", "Receipt", "thanks"));

        ArgumentCaptor<SimpleMailMessage> captor = ArgumentCaptor.forClass(SimpleMailMessage.class);
        verify(mail).send(captor.capture());
        verify(mail, never()).createMimeMessage();
        assertThat(captor.getValue().getTo()).containsExactly("ada@example.com");
        assertThat(captor.getValue().getFrom()).isEqualTo("billing@acme.test");
        assertThat(captor.getValue().getText()).isEqualTo("thanks");
    }

    @Test
    void smtpSenderUsesMultipartMimeMessageWhenHtmlIsPresent() {
        JavaMailSender mail = mock(JavaMailSender.class);
        MimeMessage mime = mock(MimeMessage.class);
        when(mail.createMimeMessage()).thenReturn(mime);

        new SmtpPayEmailSender(mail, "billing@acme.test")
                .send(new PayEmail("ada@example.com", "Receipt", "thanks", "<p>thanks</p>"));

        verify(mail).createMimeMessage();
        verify(mail).send(any(MimeMessage.class));
    }
}
