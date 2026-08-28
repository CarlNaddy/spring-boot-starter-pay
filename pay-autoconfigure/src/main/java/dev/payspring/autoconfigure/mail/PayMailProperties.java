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
package dev.payspring.autoconfigure.mail;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.NestedConfigurationProperty;

/**
 * {@code pay.mail.*} — the billing-email switches. {@link #enabled} is the master
 * kill switch; each email type also has its own flag. Defaults: receipt, refund,
 * payment-action-required, and trial-will-end on; subscription-renewal off.
 */
@ConfigurationProperties(prefix = "pay.mail")
public class PayMailProperties {

    /** Master switch for every billing email. */
    private boolean enabled = true;

    /** {@code From} address for billing emails (falls back to {@code spring.mail.username}). */
    private String from;

    @NestedConfigurationProperty
    private final Type receipt = new Type(true);
    @NestedConfigurationProperty
    private final Type refund = new Type(true);
    @NestedConfigurationProperty
    private final Type paymentActionRequired = new Type(true);
    @NestedConfigurationProperty
    private final Type trialWillEnd = new Type(true);
    @NestedConfigurationProperty
    private final Type renewal = new Type(false);

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public String getFrom() {
        return from;
    }

    public void setFrom(String from) {
        this.from = from;
    }

    public Type getReceipt() {
        return receipt;
    }

    public Type getRefund() {
        return refund;
    }

    public Type getPaymentActionRequired() {
        return paymentActionRequired;
    }

    public Type getTrialWillEnd() {
        return trialWillEnd;
    }

    public Type getRenewal() {
        return renewal;
    }

    /** {@code true} when the master switch and {@code type} are both on. */
    public boolean isTypeEnabled(Type type) {
        return enabled && type.isEnabled();
    }

    /** One email type's switch. */
    public static class Type {

        private boolean enabled;

        public Type() {
        }

        Type(boolean enabled) {
            this.enabled = enabled;
        }

        public boolean isEnabled() {
            return enabled;
        }

        public void setEnabled(boolean enabled) {
            this.enabled = enabled;
        }
    }
}
