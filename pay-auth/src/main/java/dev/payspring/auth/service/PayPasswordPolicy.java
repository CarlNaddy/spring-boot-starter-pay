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

import dev.payspring.auth.exception.AuthExceptions.WeakPasswordException;
import dev.payspring.auth.token.CommonPasswords;

/**
 * The single place password strength is enforced (registration, reset, and
 * change-password all call it): at least {@code minLength} characters and not on
 * the shipped common-password blocklist.
 */
public class PayPasswordPolicy {

    private final int minLength;
    private final CommonPasswords commonPasswords;

    public PayPasswordPolicy(int minLength, CommonPasswords commonPasswords) {
        this.minLength = minLength;
        this.commonPasswords = commonPasswords;
    }

    /**
     * @throws WeakPasswordException if the password is too short or blocklisted
     */
    public void check(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < minLength) {
            throw new WeakPasswordException("Password must be at least " + minLength + " characters");
        }
        if (commonPasswords.contains(rawPassword)) {
            throw new WeakPasswordException("That password is too common — choose a less predictable one");
        }
    }
}
