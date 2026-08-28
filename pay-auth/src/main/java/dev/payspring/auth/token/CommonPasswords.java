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

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;

/**
 * The shipped common-password blocklist, loaded once from
 * {@code /pay/auth/common-passwords.txt} (one entry per line, {@code #} comments
 * ignored) into an in-memory {@link Set}. {@link #contains(String)} is
 * case-insensitive.
 */
public final class CommonPasswords {

    private static final String RESOURCE = "/pay/auth/common-passwords.txt";

    private final Set<String> blocked;

    public CommonPasswords() {
        this(RESOURCE);
    }

    CommonPasswords(String resource) {
        this.blocked = load(resource);
    }

    /** {@code true} if {@code password} appears in the blocklist (case-insensitive). */
    public boolean contains(String password) {
        return password != null && blocked.contains(password.toLowerCase(Locale.ROOT));
    }

    public int size() {
        return blocked.size();
    }

    private static Set<String> load(String resource) {
        Set<String> set = new HashSet<>();
        try (InputStream in = CommonPasswords.class.getResourceAsStream(resource)) {
            if (in == null) {
                throw new IllegalStateException("Missing blocklist resource: " + resource);
            }
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    String trimmed = line.trim();
                    if (!trimmed.isEmpty() && !trimmed.startsWith("#")) {
                        set.add(trimmed.toLowerCase(Locale.ROOT));
                    }
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return set;
    }
}
