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
package dev.payspring.core.exception;

/**
 * The signature on an inbound webhook payload could not be verified against the
 * configured signing secret. The webhook endpoint translates this to an HTTP
 * {@code 400}.
 */
public class PayInvalidWebhookSignatureException extends PayException {

    public PayInvalidWebhookSignatureException(String message) {
        super(message);
    }

    public PayInvalidWebhookSignatureException(String message, Throwable cause) {
        super(message, cause);
    }
}
