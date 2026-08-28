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
package dev.payspring.auth.service;

import dev.payspring.auth.PayAuthSettings;
import dev.payspring.auth.model.PayUser;
import dev.payspring.mail.PayEmail;
import dev.payspring.mail.PayEmailSender;
import dev.payspring.mail.PayMailTemplates;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Builds the two auth emails from the shared {@link PayMailTemplates} and sends
 * them through the shared {@link PayEmailSender}. {@code pay-auth} ships the
 * {@code verification} and {@code password-reset} templates but defines no sender
 * of its own — {@code pay-mail} owns transport selection.
 *
 * <p>Action links are {@code pay.auth.base-url} + the endpoint path. A send that
 * throws is logged, not propagated, so a transient mail outage never fails a
 * registration or reset request.</p>
 */
public class PayAuthMailService {

    private static final Logger log = LoggerFactory.getLogger(PayAuthMailService.class);

    private final PayEmailSender sender;
    private final PayMailTemplates templates;
    private final PayAuthSettings settings;

    public PayAuthMailService(PayEmailSender sender, PayMailTemplates templates, PayAuthSettings settings) {
        this.sender = sender;
        this.templates = templates;
        this.settings = settings;
    }

    public void sendVerification(PayUser user, String token) {
        String link = settings.link("/pay/auth/verify?token=" + token);
        send(user.getEmail(), "verification", "Confirm your email address",
                Map.of("name", displayName(user), "link", link,
                        "ttlHours", settings.emailVerificationTtl().toHours()));
    }

    public void sendPasswordReset(PayUser user, String token) {
        String link = settings.link("/pay/auth/password-reset/confirm?token=" + token);
        send(user.getEmail(), "password-reset", "Reset your password",
                Map.of("name", displayName(user), "link", link,
                        "ttlMinutes", settings.passwordResetTtl().toMinutes()));
    }

    private void send(String to, String templateKey, String subject, Map<String, Object> model) {
        try {
            PayMailTemplates.Rendered rendered = templates.render(templateKey, model);
            sender.send(new PayEmail(to, subject, rendered.text(), rendered.html()));
        } catch (RuntimeException e) {
            log.error("Failed to send '{}' auth email to {} — continuing", templateKey, to, e);
        }
    }

    private static String displayName(PayUser user) {
        return user.getName() != null && !user.getName().isBlank() ? user.getName() : user.getEmail();
    }
}
