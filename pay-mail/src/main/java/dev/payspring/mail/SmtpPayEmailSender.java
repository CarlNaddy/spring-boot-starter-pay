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

import jakarta.mail.MessagingException;
import jakarta.mail.internet.MimeMessage;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;

/**
 * {@link PayEmailSender} backed by Spring's {@link JavaMailSender}. Sends a
 * multipart {@link MimeMessage} (text + HTML) when {@link PayEmail#hasHtml()},
 * otherwise a plain {@link SimpleMailMessage}. Active when {@code spring.mail.host}
 * is configured.
 */
public class SmtpPayEmailSender implements PayEmailSender {

    private final JavaMailSender mailSender;
    private final String from;

    public SmtpPayEmailSender(JavaMailSender mailSender, String from) {
        this.mailSender = mailSender;
        this.from = from;
    }

    @Override
    public void send(PayEmail email) {
        if (email.hasHtml()) {
            sendMultipart(email);
        } else {
            sendPlain(email);
        }
    }

    private void sendPlain(PayEmail email) {
        SimpleMailMessage message = new SimpleMailMessage();
        applyFrom(message);
        message.setTo(email.to());
        message.setSubject(email.subject());
        message.setText(email.textBody());
        mailSender.send(message);
    }

    private void applyFrom(SimpleMailMessage message) {
        if (from != null && !from.isBlank()) {
            message.setFrom(from);
        }
    }

    private void sendMultipart(PayEmail email) {
        MimeMessage message = mailSender.createMimeMessage();
        try {
            MimeMessageHelper helper = new MimeMessageHelper(message, true, "UTF-8");
            if (from != null && !from.isBlank()) {
                helper.setFrom(from);
            }
            helper.setTo(email.to());
            helper.setSubject(email.subject());
            helper.setText(email.textBody(), email.htmlBody());
        } catch (MessagingException e) {
            throw new IllegalStateException("Failed to build email '" + email.subject() + "'", e);
        }
        mailSender.send(message);
    }
}
