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
package dev.payspring.mail;

import java.util.Map;

/**
 * Renders the HTML body of a billing email. The only implementation,
 * {@link ThymeleafHtmlBodyRenderer}, is instantiated solely when Thymeleaf is on
 * the classpath — this interface keeps {@link PayMailTemplates} free of any
 * Thymeleaf reference so it loads in a text-only application.
 */
@FunctionalInterface
public interface HtmlBodyRenderer {

    /**
     * @return the rendered HTML for {@code templateKey}, or {@code null} if none exists
     */
    String render(String templateKey, Map<String, Object> model);
}
