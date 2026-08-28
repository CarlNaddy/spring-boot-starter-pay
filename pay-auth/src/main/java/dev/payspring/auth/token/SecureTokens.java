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
package dev.payspring.auth.token;

import java.security.SecureRandom;
import java.util.Base64;

/**
 * Generates the random, url-safe strings used as email-verification and
 * password-reset tokens. 32 bytes (256 bits) of {@link SecureRandom}, base64url,
 * no padding.
 *
 * <p>v1 stores these tokens as-is; hashing at rest is a v1.1 hardening and does
 * not change the column layout.</p>
 */
public final class SecureTokens {

    private static final SecureRandom RANDOM = new SecureRandom();
    private static final Base64.Encoder ENCODER = Base64.getUrlEncoder().withoutPadding();

    /** Default token size in bytes. */
    public static final int DEFAULT_BYTES = 32;

    private SecureTokens() {
    }

    public static String urlSafe() {
        return urlSafe(DEFAULT_BYTES);
    }

    public static String urlSafe(int bytes) {
        if (bytes < 16) {
            throw new IllegalArgumentException("token must be at least 16 bytes, got " + bytes);
        }
        byte[] buffer = new byte[bytes];
        RANDOM.nextBytes(buffer);
        return ENCODER.encodeToString(buffer);
    }
}
