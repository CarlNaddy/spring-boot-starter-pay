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
package dev.payspring.core.processor.fake;

import static org.assertj.core.api.Assertions.assertThat;

import dev.payspring.core.event.PayWebhookEvent;
import org.junit.jupiter.api.Test;

class FakeSupportTest {

    @Test
    void fakeIdsCountFromOnePerInstance() {
        FakeIds ids = new FakeIds();
        assertThat(ids.next("fake_cus")).isEqualTo("fake_cus_1");
        assertThat(ids.next("fake_cus")).isEqualTo("fake_cus_2");
        assertThat(ids.nextNumber()).isEqualTo(3L);

        assertThat(new FakeIds().next("fake_cus")).isEqualTo("fake_cus_1");
    }

    @Test
    void fakeWebhooksEnvelopeHasTheExpectedShape() {
        String body = FakeWebhooks.envelope(PayWebhookEvent.Type.INVOICE_PAID, "fake_in_7", "fake_evt_7");

        assertThat(body).isEqualTo(
                "{\"type\": \"INVOICE_PAID\", \"id\": \"fake_evt_7\", \"data\": {\"id\": \"fake_in_7\"}}");
    }

    @Test
    void newEventIdsAreUnique() {
        assertThat(FakeWebhooks.newEventId()).isNotEqualTo(FakeWebhooks.newEventId());
    }
}
