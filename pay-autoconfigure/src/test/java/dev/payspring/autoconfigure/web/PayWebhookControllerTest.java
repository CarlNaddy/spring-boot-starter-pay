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
package dev.payspring.autoconfigure.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.exception.PayInvalidWebhookSignatureException;
import dev.payspring.core.processor.PaymentProcessor;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.sync.PayStateSynchronizer;
import dev.payspring.core.sync.PayStateSynchronizer.SyncOutcome;
import dev.payspring.core.webhook.WebhookIdempotencyGuard;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

class PayWebhookControllerTest {

    private final PaymentProcessorRegistry registry = mock(PaymentProcessorRegistry.class);
    private final PayEventDispatcher dispatcher = mock(PayEventDispatcher.class);
    private final WebhookIdempotencyGuard guard = mock(WebhookIdempotencyGuard.class);
    private final PayStateSynchronizer synchronizer = mock(PayStateSynchronizer.class);
    private final PaymentProcessor stripe = mock(PaymentProcessor.class);

    private MockMvc mvc;

    private static PayWebhookEvent event() {
        return new PayWebhookEvent("stripe", "evt_1", PayWebhookEvent.Type.CHARGE_SUCCEEDED,
                Instant.EPOCH, Map.of(PayWebhookEvent.CHARGE_ID, "pi_1"));
    }

    @BeforeEach
    void setUp() {
        when(stripe.name()).thenReturn("stripe");
        when(registry.find("stripe")).thenReturn(Optional.of(stripe));
        when(registry.find(eq("paddle"))).thenReturn(Optional.empty());
        when(synchronizer.sync(any())).thenReturn(SyncOutcome.UPDATED);
        PayWebhookController controller = new PayWebhookController(
                registry, dispatcher, guard, synchronizer, PayWebhookObserver.NOOP);
        mvc = MockMvcBuilders.standaloneSetup(controller)
                .addPlaceholderValue("pay.webhook-path", "/pay/webhooks")
                .build();
    }

    @Test
    void unknownProcessorIs404() throws Exception {
        mvc.perform(post("/pay/webhooks/paddle").content("{}")).andExpect(status().isNotFound());
        verify(dispatcher, never()).dispatch(any(), anyString());
    }

    @Test
    void badSignatureIs400AndDoesNotDispatch() throws Exception {
        when(stripe.parseWebhook(anyString(), any()))
                .thenThrow(new PayInvalidWebhookSignatureException("bad sig"));

        mvc.perform(post("/pay/webhooks/stripe").header("Stripe-Signature", "t=1,v1=bad").content("{}"))
                .andExpect(status().isBadRequest());

        verify(dispatcher, never()).dispatch(any(), anyString());
    }

    @Test
    void freshEventIsDispatchedAndMarkedProcessed() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(eq("stripe"), eq("evt_1"), anyString(), anyString())).thenReturn(true);

        mvc.perform(post("/pay/webhooks/stripe").content("{\"hello\":1}")).andExpect(status().isOk());

        verify(dispatcher).dispatch(any(PayWebhookEvent.class), eq("{\"hello\":1}"));
        verify(guard).markProcessed("stripe", "evt_1");
    }

    @Test
    void duplicateEventIs409WithNoDispatch() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString())).thenReturn(false);

        mvc.perform(post("/pay/webhooks/stripe").content("{}")).andExpect(status().isConflict());

        verify(dispatcher, never()).dispatch(any(), anyString());
        verify(guard, never()).markProcessed(anyString(), anyString());
    }

    @Test
    void dispatcherFailureIs500() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString())).thenReturn(true);
        doThrow(new RuntimeException("db down")).when(dispatcher).dispatch(any(), anyString());

        mvc.perform(post("/pay/webhooks/stripe").content("{}")).andExpect(status().isInternalServerError());
    }

    @Test
    void guardFailureBeforeDispatchIs500() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString()))
                .thenThrow(new RuntimeException("guard exploded"));

        mvc.perform(post("/pay/webhooks/stripe").content("{}")).andExpect(status().isInternalServerError());
    }

    @Test
    void syncRunsBeforeDispatch() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString())).thenReturn(true);

        mvc.perform(post("/pay/webhooks/stripe").content("{}")).andExpect(status().isOk());

        var order = org.mockito.Mockito.inOrder(synchronizer, dispatcher, guard);
        order.verify(synchronizer).sync(any());
        order.verify(dispatcher).dispatch(any(), anyString());
        order.verify(guard).markProcessed("stripe", "evt_1");
    }

    @Test
    void syncFailureIs500AndLeavesEventUnprocessed() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString())).thenReturn(true);
        when(synchronizer.sync(any())).thenThrow(new RuntimeException("stripe retrieve failed"));

        mvc.perform(post("/pay/webhooks/stripe").content("{}")).andExpect(status().isInternalServerError());

        verify(dispatcher, never()).dispatch(any(), anyString());
        verify(guard, never()).markProcessed(anyString(), anyString());
    }

    @Test
    void skippedSyncOutcomeStillDispatchesAnd200() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString())).thenReturn(true);
        when(synchronizer.sync(any())).thenReturn(SyncOutcome.SKIPPED_STALE);

        mvc.perform(post("/pay/webhooks/stripe").content("{}")).andExpect(status().isOk());

        verify(dispatcher).dispatch(any(), anyString());
        verify(guard).markProcessed("stripe", "evt_1");
    }

    @Test
    void duplicateEventDoesNotRunSync() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString())).thenReturn(false);

        mvc.perform(post("/pay/webhooks/stripe").content("{}")).andExpect(status().isConflict());

        verify(synchronizer, never()).sync(any());
    }

    @Test
    void rawBodyIsPassedToParseWebhookUnchanged() throws Exception {
        when(stripe.parseWebhook(anyString(), any())).thenReturn(event());
        when(guard.markReceived(anyString(), anyString(), anyString(), anyString())).thenReturn(true);
        String body = "{\"id\":\"evt_1\",\"spaces\":\"  keep  \",\"unicode\":\"café\"}";

        mvc.perform(post("/pay/webhooks/stripe").content(body)).andExpect(status().isOk());

        ArgumentCaptor<String> captor = ArgumentCaptor.forClass(String.class);
        verify(stripe).parseWebhook(captor.capture(), any());
        assertThat(captor.getValue()).isEqualTo(body);
    }
}
