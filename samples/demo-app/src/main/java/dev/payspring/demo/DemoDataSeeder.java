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
package dev.payspring.demo;

import dev.payspring.auth.model.PayUser;
import dev.payspring.auth.repository.PayUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Development convenience: seeds a verified {@code ROLE_PAY_ADMIN} user
 * ({@code admin@example.com} / {@code demo-admin-password}) on startup so
 * {@code /pay/admin} is immediately usable in the running sample. Never active
 * under the {@code test} profile.
 */
@Component
@Profile("!test")
public class DemoDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    static final String ADMIN_EMAIL = "admin@example.com";
    static final String ADMIN_PASSWORD = "demo-admin-password";

    private final PayUserRepository users;
    private final PasswordEncoder encoder;

    public DemoDataSeeder(PayUserRepository users, PasswordEncoder encoder) {
        this.users = users;
        this.encoder = encoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (users.findByEmailIgnoreCase(ADMIN_EMAIL).isPresent()) {
            return;
        }
        PayUser admin = new PayUser(ADMIN_EMAIL, encoder.encode(ADMIN_PASSWORD));
        admin.setEmailVerified(true);
        admin.getRoles().add("PAY_ADMIN");
        users.save(admin);
        log.info("Seeded admin user {} (roles {}) — sign in and open /pay/admin", ADMIN_EMAIL, admin.getRoles());
    }
}
