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
 * Raised when a payment provider rejects or fails an operation. Carries the
 * processor key (e.g. {@code "stripe"}) and the provider's own raw error code so
 * callers can branch on it without importing the provider SDK.
 */
public class PayProcessorException extends PayException {

    private final String processor;
    private final String rawCode;

    public PayProcessorException(String processor, String rawCode, String message, Throwable cause) {
        super(message, cause);
        this.processor = processor;
        this.rawCode = rawCode;
    }

    public PayProcessorException(String processor, String rawCode, String message) {
        this(processor, rawCode, message, null);
    }

    /** The processor that produced this error, e.g. {@code "stripe"}. */
    public String getProcessor() {
        return processor;
    }

    /** The provider's raw error/decline code, or {@code null} if none was supplied. */
    public String getRawCode() {
        return rawCode;
    }
}
