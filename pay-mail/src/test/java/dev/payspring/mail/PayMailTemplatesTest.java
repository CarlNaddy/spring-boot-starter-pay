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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PayMailTemplatesTest {

    @Test
    void textIsAlwaysRenderedAndHtmlIsNullWithoutARenderer() {
        PayMailTemplates templates = new PayMailTemplates();

        PayMailTemplates.Rendered rendered = templates.render("unit-receipt",
                Map.of("businessName", "Acme", "amount", "12.00", "currency", "USD",
                        "last4", "4242", "reference", "pi_1"));

        assertThat(rendered.html()).isNull();
        assertThat(rendered.text())
                .contains("Acme receipt")
                .contains("Amount: 12.00 USD")
                .contains("Card ending 4242")
                .doesNotContain("${");
    }

    @Test
    void unknownVariablesInterpolateToEmptyString() {
        Map<String, Object> model = new HashMap<>();
        model.put("businessName", "Acme");

        String text = new PayMailTemplates().render("unit-refund", model).text();

        assertThat(text).contains("Acme refund").contains("Refunded ").doesNotContain("${");
    }

    @Test
    void missingTemplateKeyRaisesAClearError() {
        assertThatThrownBy(() -> new PayMailTemplates().render("no-such-template", Map.of()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("templates/pay/mail/no-such-template.txt");
    }

    @Test
    void htmlComesFromTheRendererWhenPresent() {
        HtmlBodyRenderer renderer = (key, model) -> "<p>" + model.get("businessName") + "</p>";

        PayMailTemplates.Rendered rendered = new PayMailTemplates(renderer)
                .render("unit-receipt", Map.of("businessName", "Acme"));

        assertThat(rendered.html()).isEqualTo("<p>Acme</p>");
        assertThat(rendered.text()).contains("Acme receipt");
    }

    @Test
    void htmlIsNullWhenTheRendererYieldsNothing() {
        HtmlBodyRenderer renderer = (key, model) -> null;

        assertThat(new PayMailTemplates(renderer).render("unit-receipt", Map.of()).html()).isNull();
    }
}
