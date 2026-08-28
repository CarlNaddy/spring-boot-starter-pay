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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import dev.payspring.auth.service.PayPasswordPolicy;
import dev.payspring.auth.exception.AuthExceptions.WeakPasswordException;
import org.junit.jupiter.api.Test;

class TokenSupportTest {

    @Test
    void secureTokensAreUrlSafeUniqueAndSized() {
        String a = SecureTokens.urlSafe();
        String b = SecureTokens.urlSafe();
        assertThat(a).isNotEqualTo(b).matches("[A-Za-z0-9_-]+");
        assertThat(a.length()).isGreaterThanOrEqualTo(40);
        assertThatThrownBy(() -> SecureTokens.urlSafe(8)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void commonPasswordsAreDetectedCaseInsensitively() {
        CommonPasswords blocklist = new CommonPasswords();
        assertThat(blocklist.size()).isGreaterThan(20);
        assertThat(blocklist.contains("password")).isTrue();
        assertThat(blocklist.contains("PASSWORD")).isTrue();
        assertThat(blocklist.contains("a-very-unlikely-passphrase-9271")).isFalse();
    }

    @Test
    void passwordPolicyRejectsShortPasswords() {
        PayPasswordPolicy policy = new PayPasswordPolicy(12, new CommonPasswords());

        assertThatThrownBy(() -> policy.check("short"))
                .isInstanceOf(WeakPasswordException.class).hasMessageContaining("at least 12");
        assertThatThrownBy(() -> policy.check(null)).isInstanceOf(WeakPasswordException.class);
    }

    @Test
    void passwordPolicyRejectsBlocklistedPasswordsAndAcceptsAStrongOne() {
        PayPasswordPolicy lenientLength = new PayPasswordPolicy(6, new CommonPasswords());

        assertThatThrownBy(() -> lenientLength.check("qwerty"))
                .isInstanceOf(WeakPasswordException.class).hasMessageContaining("too common");

        PayPasswordPolicy policy = new PayPasswordPolicy(12, new CommonPasswords());
        policy.check("correct-horse-battery-staple-9271"); // long, not blocklisted → no exception
    }
}
