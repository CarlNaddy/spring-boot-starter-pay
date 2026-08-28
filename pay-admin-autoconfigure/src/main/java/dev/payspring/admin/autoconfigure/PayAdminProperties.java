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
package dev.payspring.admin.autoconfigure;

import dev.payspring.admin.PayAdminSettings;
import jakarta.annotation.PostConstruct;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds the {@code pay.admin.*} namespace and produces the framework-free
 * {@link PayAdminSettings} the {@code pay-admin} beans consume. Invalid values
 * fail fast at startup via {@link #validate()}.
 */
@ConfigurationProperties(prefix = "pay.admin")
public class PayAdminProperties {

    /** Master switch for the admin UI and its path-scoped security chain. */
    private boolean enabled = true;

    /** Base path every admin route is mounted under. Must start with {@code /} and not end with one. */
    private String path = "/pay/admin";

    /**
     * Authority a principal must hold to reach any admin route. Matched with or
     * without a {@code ROLE_} prefix.
     */
    private String requiredAuthority = "ROLE_PAY_ADMIN";

    /** When {@code true}, all mutating actions return {@code 403} and their controls are hidden. */
    private boolean readOnly = false;

    /** Rows per page in every list view. */
    private int pageSize = 25;

    @PostConstruct
    public void validate() {
        if (path == null || !path.startsWith("/") || (path.length() > 1 && path.endsWith("/"))) {
            throw new IllegalStateException(
                    "pay.admin.path must start with '/' and not end with '/', was: " + path);
        }
        if (requiredAuthority == null || requiredAuthority.isBlank()) {
            throw new IllegalStateException("pay.admin.required-authority must not be blank");
        }
        if (pageSize < 1 || pageSize > 500) {
            throw new IllegalStateException("pay.admin.page-size must be between 1 and 500, was: " + pageSize);
        }
    }

    public PayAdminSettings toSettings() {
        return new PayAdminSettings(path, requiredAuthority, readOnly, pageSize);
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getPath() {
        return path;
    }

    public void setPath(String path) {
        this.path = path;
    }

    public String getRequiredAuthority() {
        return requiredAuthority;
    }

    public void setRequiredAuthority(String requiredAuthority) {
        this.requiredAuthority = requiredAuthority;
    }

    public boolean isReadOnly() {
        return readOnly;
    }

    public void setReadOnly(boolean readOnly) {
        this.readOnly = readOnly;
    }

    public int getPageSize() {
        return pageSize;
    }

    public void setPageSize(int pageSize) {
        this.pageSize = pageSize;
    }
}
