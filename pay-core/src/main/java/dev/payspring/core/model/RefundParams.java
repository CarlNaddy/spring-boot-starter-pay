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
package dev.payspring.core.model;

/**
 * Inputs for a refund.
 *
 * @param amount amount to refund, or {@code null} for a full refund of the
 *               remaining charged amount
 * @param reason optional reason recorded with the processor
 */
public record RefundParams(Money amount, String reason) {

    /** A full refund with no stated reason. */
    public static RefundParams full() {
        return new RefundParams(null, null);
    }
}
