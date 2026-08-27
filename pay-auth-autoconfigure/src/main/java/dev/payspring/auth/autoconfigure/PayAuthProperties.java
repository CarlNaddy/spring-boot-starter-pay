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
package dev.payspring.auth.autoconfigure;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.util.List;

@ConfigurationProperties(prefix = "pay.auth")
public class PayAuthProperties {

    /** Whether to install the default SecurityFilterChain at all. Set false to fully own security config. */
    private boolean autoSecurityConfig = true;

    /** Paths that bypass authentication entirely (in addition to webhooks, which are always open). */
    private List<String> publicPaths = List.of("/pay/auth/register", "/login/**", "/oauth2/**");

    /** Whether new password-registered accounts require email confirmation before login. */
    private boolean requireEmailVerification = true;

    public boolean isAutoSecurityConfig() { return autoSecurityConfig; }
    public void setAutoSecurityConfig(boolean value) { this.autoSecurityConfig = value; }
    public List<String> getPublicPaths() { return publicPaths; }
    public void setPublicPaths(List<String> value) { this.publicPaths = value; }
    public boolean isRequireEmailVerification() { return requireEmailVerification; }
    public void setRequireEmailVerification(boolean value) { this.requireEmailVerification = value; }
}
