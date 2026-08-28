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
package dev.payspring.admin.web;

import dev.payspring.admin.action.AdminActionException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ExceptionHandler;

/**
 * Maps {@link AdminActionException} onto HTTP status codes for the action routes:
 * read-only mode → {@code 403}, missing entity → {@code 404}, an action invalid
 * for the current state → {@code 409}. Scoped to the admin controllers so it
 * never intercepts the host application's own error handling.
 */
@ControllerAdvice(assignableTypes = {AdminController.class, AdminActionController.class})
public class AdminExceptionHandler {

    @ExceptionHandler(AdminActionException.class)
    public ResponseEntity<String> handle(AdminActionException ex) {
        HttpStatus status = switch (ex.getKind()) {
            case READ_ONLY -> HttpStatus.FORBIDDEN;
            case NOT_FOUND -> HttpStatus.NOT_FOUND;
            case INVALID_STATE -> HttpStatus.CONFLICT;
        };
        return ResponseEntity.status(status).body(ex.getMessage());
    }
}
