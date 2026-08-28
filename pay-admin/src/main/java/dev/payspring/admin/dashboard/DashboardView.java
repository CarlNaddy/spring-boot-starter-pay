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
package dev.payspring.admin.dashboard;

import java.util.Map;

/**
 * The read model behind {@code GET ${pay.admin.path}/}. Every figure is derived
 * from the local mirror tables — no processor call.
 *
 * @param activeSubscriptions count of {@code ACTIVE} + {@code TRIALING} subscriptions
 * @param mrrApproxCents       approximate monthly recurring revenue in minor units,
 *                             summed from {@code PayPrice} amounts normalised to a month
 * @param mrrCurrency          ISO-4217 code the MRR figure is expressed in (the most
 *                             common currency among counted subscriptions)
 * @param mrrExcludedNoPrice   active subscriptions skipped because their price has no
 *                             local {@code PayPrice} row
 * @param chargeTotalsCents    last-30-day charge amount totals keyed by
 *                             {@code PayCharge.ChargeStatus} name
 * @param chargeCounts         last-30-day charge counts keyed by status name
 * @param webhooksUnprocessed  webhook-log rows with no {@code processedAt}
 */
public record DashboardView(
        long activeSubscriptions,
        long mrrApproxCents,
        String mrrCurrency,
        long mrrExcludedNoPrice,
        Map<String, Long> chargeTotalsCents,
        Map<String, Long> chargeCounts,
        long webhooksUnprocessed) {
}
