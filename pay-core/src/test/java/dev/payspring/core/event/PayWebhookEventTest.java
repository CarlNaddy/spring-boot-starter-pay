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
package dev.payspring.core.event;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class PayWebhookEventTest {

    @Test
    void idAccessorReadsRawData() {
        Map<String, Object> data = new HashMap<>();
        data.put(PayWebhookEvent.CHARGE_ID, "pi_1");
        data.put("count", 3);
        var event = new PayWebhookEvent("stripe", "evt_1", PayWebhookEvent.Type.CHARGE_SUCCEEDED, Instant.EPOCH, data);

        assertThat(event.id(PayWebhookEvent.CHARGE_ID)).isEqualTo("pi_1");
        assertThat(event.id("count")).isEqualTo("3");
        assertThat(event.id("missing")).isNull();
        assertThat(event.processor()).isEqualTo("stripe");
        assertThat(event.processorEventId()).isEqualTo("evt_1");
    }

    @Test
    void idAccessorToleratesNullRawData() {
        var event = new PayWebhookEvent("stripe", "evt_1", PayWebhookEvent.Type.UNKNOWN, Instant.EPOCH, null);
        assertThat(event.id(PayWebhookEvent.CHARGE_ID)).isNull();
    }
}
