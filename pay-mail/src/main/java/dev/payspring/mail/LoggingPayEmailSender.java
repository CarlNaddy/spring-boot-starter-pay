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

/**
 * A real, transport-less {@link PayEmailSender}: it "sends" by logging the
 * recipient, subject, and full text body (which carries any links) at INFO. This
 * is the zero-config development default — nothing to install, and every email
 * the app would have sent is visible in the console.
 *
 * <p>Not for production. Configure {@code spring.mail.*} to activate
 * {@link SmtpPayEmailSender} instead.</p>
 */
public class LoggingPayEmailSender implements PayEmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingPayEmailSender.class);

    @Override
    public void send(PayEmail email) {
        log.info("[pay-mail] would send email\n  to: {}\n  subject: {}\n  body:\n{}",
                email.to(), email.subject(), indent(email.textBody()));
    }

    private static String indent(String body) {
        if (body == null) {
            return "    (empty)";
        }
        return body.lines().map(line -> "    " + line).reduce((a, b) -> a + "\n" + b).orElse("    (empty)");
    }
}
