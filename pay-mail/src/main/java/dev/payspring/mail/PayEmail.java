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

/**
 * A ready-to-send email. {@code textBody} is always present; {@code htmlBody} is
 * {@code null} unless an HTML template engine was available at render time.
 *
 * @param to       recipient address
 * @param subject  subject line
 * @param textBody plain-text body (always populated)
 * @param htmlBody HTML body, or {@code null}
 */
public record PayEmail(String to, String subject, String textBody, String htmlBody) {

    /** A text-only email. */
    public static PayEmail text(String to, String subject, String textBody) {
        return new PayEmail(to, subject, textBody, null);
    }

    public boolean hasHtml() {
        return htmlBody != null && !htmlBody.isBlank();
    }
}
