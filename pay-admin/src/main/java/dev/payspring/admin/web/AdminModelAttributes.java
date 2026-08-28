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

import dev.payspring.admin.PayAdminSettings;
import java.security.Principal;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/**
 * Adds the attributes every admin template's layout fragment needs — the
 * configured base path, the read-only flag, and the acting operator's name.
 * Scoped to {@link dev.payspring.admin.web} so it never touches the host app's
 * own controllers.
 */
@ControllerAdvice(assignableTypes = {AdminController.class, AdminActionController.class})
public class AdminModelAttributes {

    private final PayAdminSettings settings;

    public AdminModelAttributes(PayAdminSettings settings) {
        this.settings = settings;
    }

    @ModelAttribute("adminBasePath")
    public String adminBasePath() {
        return settings.path();
    }

    @ModelAttribute("adminReadOnly")
    public boolean adminReadOnly() {
        return settings.readOnly();
    }

    @ModelAttribute("adminActor")
    public String adminActor(Principal principal) {
        return principal != null ? principal.getName() : "anonymous";
    }
}
