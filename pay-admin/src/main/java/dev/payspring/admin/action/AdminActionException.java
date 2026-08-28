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
package dev.payspring.admin.action;

/**
 * Raised by {@link AdminActionService} when an action cannot proceed. The
 * {@link #getKind()} maps to an HTTP status in the admin controller advice.
 */
public class AdminActionException extends RuntimeException {

    /** Why the action failed. */
    public enum Kind {
        /** {@code pay.admin.read-only=true}; no mutations allowed → {@code 403}. */
        READ_ONLY,
        /** The referenced entity does not exist locally → {@code 404}. */
        NOT_FOUND,
        /** The action is not valid for the entity's current state → {@code 409}. */
        INVALID_STATE
    }

    private final Kind kind;

    public AdminActionException(Kind kind, String message) {
        super(message);
        this.kind = kind;
    }

    public Kind getKind() {
        return kind;
    }
}
