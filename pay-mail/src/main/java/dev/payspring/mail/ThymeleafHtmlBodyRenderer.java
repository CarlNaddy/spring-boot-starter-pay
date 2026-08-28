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
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.thymeleaf.ITemplateEngine;
import org.thymeleaf.context.Context;

/**
 * {@link HtmlBodyRenderer} backed by the host application's Thymeleaf
 * {@link ITemplateEngine}. Templates are resolved as {@code pay/mail/<key>}
 * (i.e. {@code templates/pay/mail/<key>.html}). A missing HTML template is not an
 * error — the caller still sends the text body.
 *
 * <p>Loaded only when {@code org.thymeleaf} is on the classpath.</p>
 */
public class ThymeleafHtmlBodyRenderer implements HtmlBodyRenderer {

    private static final Logger log = LoggerFactory.getLogger(ThymeleafHtmlBodyRenderer.class);

    private final ITemplateEngine engine;

    public ThymeleafHtmlBodyRenderer(ITemplateEngine engine) {
        this.engine = engine;
    }

    @Override
    public String render(String templateKey, Map<String, Object> model) {
        Context context = new Context();
        model.forEach(context::setVariable);
        try {
            return engine.process("pay/mail/" + templateKey, context);
        } catch (RuntimeException e) {
            log.debug("No HTML template for pay-mail key '{}'; sending text only", templateKey, e);
            return null;
        }
    }
}
