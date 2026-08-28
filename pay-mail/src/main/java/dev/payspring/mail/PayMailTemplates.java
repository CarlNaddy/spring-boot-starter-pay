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

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Renders a billing email from a template key. The plain-text body always comes
 * from {@code /templates/pay/mail/<key>.txt} on the classpath with
 * {@code ${var}} interpolation from the model; the HTML body is produced by the
 * optional {@link HtmlBodyRenderer} (Thymeleaf-backed) and is {@code null} when
 * none is wired. A missing text template raises a clear error.
 *
 * <p>This class has no Thymeleaf reference, so it loads in a text-only app.</p>
 */
public class PayMailTemplates {

    private static final Pattern VAR = Pattern.compile("\\$\\{([\\w.]+)}");

    /** The two bodies for one email. {@code html} is {@code null} when no renderer is available. */
    public record Rendered(String text, String html) {
    }

    private final HtmlBodyRenderer htmlRenderer;

    public PayMailTemplates() {
        this(null);
    }

    public PayMailTemplates(HtmlBodyRenderer htmlRenderer) {
        this.htmlRenderer = htmlRenderer;
    }

    public Rendered render(String key, Map<String, Object> model) {
        String text = interpolate(loadText(key), model);
        String html = htmlRenderer == null ? null : htmlRenderer.render(key, model);
        return new Rendered(text, html);
    }

    private static String loadText(String key) {
        String path = "/templates/pay/mail/" + key + ".txt";
        try (InputStream in = PayMailTemplates.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("No pay-mail template on the classpath: " + path);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String interpolate(String template, Map<String, Object> model) {
        Matcher matcher = VAR.matcher(template);
        StringBuilder out = new StringBuilder();
        while (matcher.find()) {
            Object value = model.get(matcher.group(1));
            matcher.appendReplacement(out, Matcher.quoteReplacement(value == null ? "" : String.valueOf(value)));
        }
        matcher.appendTail(out);
        return out.toString();
    }
}
