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
package dev.payspring.admin;

/**
 * Immutable, framework-free view of the {@code pay.admin.*} configuration used by
 * every {@code pay-admin} bean. {@code pay-admin-autoconfigure} binds the
 * {@code @ConfigurationProperties} class and produces one of these, so this
 * module never depends on Spring Boot.
 *
 * @param path              base path admin routes mount under (starts with {@code /}, no trailing {@code /})
 * @param requiredAuthority authority required for every admin route
 * @param readOnly          when {@code true}, all mutating actions are refused
 * @param pageSize          rows per page in list views
 */
public record PayAdminSettings(String path, String requiredAuthority, boolean readOnly, int pageSize) {

    /** Sensible defaults for a test or programmatic setup. */
    public static PayAdminSettings defaults() {
        return new PayAdminSettings("/pay/admin", "ROLE_PAY_ADMIN", false, 25);
    }

    /** The required authority without a {@code ROLE_} prefix, for {@code hasAuthority}-style checks. */
    public String bareAuthority() {
        return requiredAuthority.startsWith("ROLE_") ? requiredAuthority.substring(5) : requiredAuthority;
    }
}
