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
package dev.payspring.auth.event;

import org.springframework.context.ApplicationEvent;

import java.util.UUID;

/**
 * Published after a new {@code PayUser} is committed to the database, whether
 * they registered with a password or via OAuth2. {@code pay-auth} has no
 * dependency on {@code pay-core} -- this event is how {@code pay-auth-autoconfigure}'s
 * optional bridge bean (see {@code PayCustomerBridgeAutoConfiguration}) finds out
 * a new user exists without either module depending on the other's classes.
 */
public class PayUserRegisteredEvent extends ApplicationEvent {

    private final UUID userId;
    private final String email;

    public PayUserRegisteredEvent(Object source, UUID userId, String email) {
        super(source);
        this.userId = userId;
        this.email = email;
    }

    public UUID userId() { return userId; }
    public String email() { return email; }
}
