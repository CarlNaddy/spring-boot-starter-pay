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
package dev.payspring.auth.exception;

/** Namespace holder — the auth exceptions are the nested types below. */
public final class AuthExceptions {

    private AuthExceptions() {
    }

    /** Base for every checked-at-the-web-layer auth failure. Unchecked. */
    public abstract static class AuthException extends RuntimeException {
        protected AuthException(String message) {
            super(message);
        }
    }

    /** Registration attempted for an address that already has an account → {@code 409}. */
    public static class EmailAlreadyRegisteredException extends AuthException {
        public EmailAlreadyRegisteredException() {
            super("An account with that email already exists");
        }
    }

    /** Password too short or on the common-password blocklist → {@code 422}. */
    public static class WeakPasswordException extends AuthException {
        public WeakPasswordException(String reason) {
            super(reason);
        }
    }

    /** Verification / reset token missing, unknown, expired, or already consumed → {@code 400}. */
    public static class InvalidTokenException extends AuthException {
        public InvalidTokenException() {
            super("This link is invalid or has expired");
        }
    }

    /** The current password supplied to {@code change-password} did not match → {@code 400}. */
    public static class IncorrectPasswordException extends AuthException {
        public IncorrectPasswordException() {
            super("The current password is incorrect");
        }
    }
}
