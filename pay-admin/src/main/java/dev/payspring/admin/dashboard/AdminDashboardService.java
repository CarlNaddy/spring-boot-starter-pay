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

import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayPrice;
import dev.payspring.core.model.PaySubscription;
import dev.payspring.core.model.PaySubscription.SubscriptionStatus;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.transaction.annotation.Transactional;

/**
 * Builds the {@link DashboardView}. The "approximate MRR" figure is a display
 * convenience — Σ (price unit amount × quantity) over live subscriptions,
 * normalised to a calendar month — not an accounting number, and the UI labels it
 * so. Subscriptions whose {@code priceId} has no {@link PayPrice} row cannot be
 * valued and are reported as an excluded count.
 */
public class AdminDashboardService {

    private static final EnumSet<SubscriptionStatus> LIVE =
            EnumSet.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.TRIALING);

    private final PaySubscriptionRepository subscriptions;
    private final PayPriceRepository prices;
    private final PayChargeRepository charges;
    private final PayWebhookEventLogRepository webhookLog;

    public AdminDashboardService(PaySubscriptionRepository subscriptions, PayPriceRepository prices,
            PayChargeRepository charges, PayWebhookEventLogRepository webhookLog) {
        this.subscriptions = subscriptions;
        this.prices = prices;
        this.charges = charges;
        this.webhookLog = webhookLog;
    }

    @Transactional(readOnly = true)
    public DashboardView build() {
        List<PaySubscription> live = subscriptions.findByStatusIn(LIVE);

        long mrrCents = 0L;
        long excluded = 0L;
        Map<String, Long> currencyTally = new LinkedHashMap<>();
        for (PaySubscription sub : live) {
            PayPrice price = prices
                    .findByProcessorAndProcessorId(sub.getCustomer().getProcessor(), sub.getPriceId())
                    .orElse(null);
            if (price == null) {
                excluded++;
                continue;
            }
            long monthly = monthlyCents(price) * Math.max(sub.getQuantity(), 0);
            mrrCents += monthly;
            currencyTally.merge(price.getUnitAmount().currency().getCurrencyCode(), monthly, Long::sum);
        }
        String mrrCurrency = currencyTally.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("USD");

        Instant since = Instant.now().minus(30, ChronoUnit.DAYS);
        Map<String, Long> totals = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (PayCharge.ChargeStatus status : PayCharge.ChargeStatus.values()) {
            totals.put(status.name(), 0L);
            counts.put(status.name(), 0L);
        }
        for (PayCharge charge : charges.findByCreatedAtAfter(since)) {
            String key = charge.getStatus().name();
            totals.merge(key, charge.getAmount().minorUnits(), Long::sum);
            counts.merge(key, 1L, Long::sum);
        }

        long activeCount = subscriptions.countByStatus(SubscriptionStatus.ACTIVE)
                + subscriptions.countByStatus(SubscriptionStatus.TRIALING);

        return new DashboardView(activeCount, mrrCents, mrrCurrency, excluded, totals, counts,
                webhookLog.countByProcessedAtIsNull());
    }

    /** Normalise one price's unit amount to a per-calendar-month figure (30-day months). */
    private static long monthlyCents(PayPrice price) {
        long amount = price.getUnitAmount().minorUnits();
        int n = Math.max(price.getIntervalCount(), 1);
        return switch (price.getInterval()) {
            case DAY -> Math.round(amount * 30.0 / n);
            case WEEK -> Math.round(amount * (30.0 / 7.0) / n);
            case MONTH -> Math.round((double) amount / n);
            case YEAR -> Math.round((double) amount / (12.0 * n));
            case ONE_TIME -> 0L;
        };
    }
}
