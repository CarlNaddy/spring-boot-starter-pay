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

import dev.payspring.core.exception.CurrencyMismatchException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Currency;
import java.util.Locale;
import java.util.Objects;

/**
 * Immutable monetary amount stored as an integer number of minor units (cents,
 * pence, …) plus an ISO-4217 {@link Currency}. There is no floating-point
 * representation anywhere in the type, matching how Stripe and the Rails Pay gem
 * model money.
 *
 * <p>All arithmetic is exact. {@code allocate} splits an amount into whole minor
 * units with no rounding remainder. {@code toMajorUnits} and {@code format}
 * respect the currency's exponent, so {@code Money.of(1000, "JPY")} is 1000 yen,
 * not 10.00.</p>
 *
 * <p>Combining two {@code Money} of different currencies throws
 * {@link CurrencyMismatchException}.</p>
 */
public final class Money implements Comparable<Money> {

    private final long minorUnits;
    private final Currency currency;

    private Money(long minorUnits, Currency currency) {
        this.minorUnits = minorUnits;
        this.currency = Objects.requireNonNull(currency, "currency");
    }

    // --- factories ---

    /** From an integer minor-unit amount and an ISO-4217 code (e.g. {@code of(1299, "USD")}). */
    public static Money of(long minorUnits, String currencyCode) {
        return new Money(minorUnits, currency(currencyCode));
    }

    /** From an integer minor-unit amount and a {@link Currency}. */
    public static Money of(long minorUnits, Currency currency) {
        return new Money(minorUnits, currency);
    }

    /** Alias for {@link #of(long, String)} — reads better at some call sites. */
    public static Money ofCents(long minorUnits, String currencyCode) {
        return of(minorUnits, currencyCode);
    }

    /** From a major-unit decimal (e.g. {@code of(new BigDecimal("12.99"), "USD")}), rounded half-up. */
    public static Money of(BigDecimal majorAmount, String currencyCode) {
        Currency c = currency(currencyCode);
        long minor = majorAmount
                .movePointRight(c.getDefaultFractionDigits())
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
        return new Money(minor, c);
    }

    /** Zero in the given currency. */
    public static Money zero(Currency currency) {
        return new Money(0L, currency);
    }

    /** Zero in the given ISO-4217 currency code. */
    public static Money zero(String currencyCode) {
        return new Money(0L, currency(currencyCode));
    }

    private static Currency currency(String code) {
        try {
            return Currency.getInstance(code.toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException | NullPointerException e) {
            throw new IllegalArgumentException("Not an ISO-4217 currency code: " + code, e);
        }
    }

    // --- accessors ---

    /** The amount in minor units (cents). */
    public long minorUnits() {
        return minorUnits;
    }

    /** Alias for {@link #minorUnits()}. */
    public long cents() {
        return minorUnits;
    }

    public Currency currency() {
        return currency;
    }

    /** The amount as a major-unit decimal scaled to the currency's exponent. */
    public BigDecimal toMajorUnits() {
        return BigDecimal.valueOf(minorUnits, currency.getDefaultFractionDigits());
    }

    // --- arithmetic ---

    public Money plus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.addExact(minorUnits, other.minorUnits), currency);
    }

    public Money minus(Money other) {
        requireSameCurrency(other);
        return new Money(Math.subtractExact(minorUnits, other.minorUnits), currency);
    }

    public Money multiply(long factor) {
        return new Money(Math.multiplyExact(minorUnits, factor), currency);
    }

    public Money multiply(BigDecimal factor, RoundingMode rounding) {
        long result = BigDecimal.valueOf(minorUnits)
                .multiply(factor)
                .setScale(0, rounding)
                .longValueExact();
        return new Money(result, currency);
    }

    public Money negate() {
        return new Money(Math.negateExact(minorUnits), currency);
    }

    public Money abs() {
        return minorUnits < 0 ? negate() : this;
    }

    public boolean isZero() {
        return minorUnits == 0L;
    }

    public boolean isNegative() {
        return minorUnits < 0L;
    }

    public boolean isPositive() {
        return minorUnits > 0L;
    }

    // --- allocation ---

    /**
     * Split into {@code parts} amounts that sum exactly to this amount. The
     * remainder (if the amount does not divide evenly) is distributed one minor
     * unit at a time to the leading parts.
     */
    public Money[] allocate(int parts) {
        if (parts <= 0) {
            throw new IllegalArgumentException("parts must be positive: " + parts);
        }
        long[] ratios = new long[parts];
        java.util.Arrays.fill(ratios, 1L);
        return allocate(ratios);
    }

    /**
     * Split proportionally to {@code ratios}, summing exactly to this amount.
     * Each ratio must be non-negative and at least one must be positive.
     */
    public Money[] allocate(long... ratios) {
        if (ratios.length == 0) {
            throw new IllegalArgumentException("at least one ratio is required");
        }
        long total = 0L;
        for (long r : ratios) {
            if (r < 0L) {
                throw new IllegalArgumentException("ratios must be non-negative");
            }
            total = Math.addExact(total, r);
        }
        if (total == 0L) {
            throw new IllegalArgumentException("at least one ratio must be positive");
        }

        long remainder = minorUnits;
        Money[] results = new Money[ratios.length];
        for (int i = 0; i < ratios.length; i++) {
            long share = Math.floorDiv(minorUnits * ratios[i], total);
            results[i] = new Money(share, currency);
            remainder -= share;
        }
        // Hand out the leftover minor units to the first parts, one at a time.
        for (int i = 0; remainder != 0 && i < results.length; i++) {
            long step = remainder > 0 ? 1L : -1L;
            results[i] = new Money(results[i].minorUnits + step, currency);
            remainder -= step;
        }
        return results;
    }

    // --- comparison ---

    @Override
    public int compareTo(Money other) {
        requireSameCurrency(other);
        return Long.compare(minorUnits, other.minorUnits);
    }

    private void requireSameCurrency(Money other) {
        if (!currency.equals(other.currency)) {
            throw new CurrencyMismatchException(currency.getCurrencyCode(), other.currency.getCurrencyCode());
        }
    }

    // --- formatting / identity ---

    /** Locale-aware display string, e.g. {@code "$12.99"} for {@code (1299, "USD")} in {@code Locale.US}. */
    public String format(Locale locale) {
        NumberFormat fmt = NumberFormat.getCurrencyInstance(locale);
        fmt.setCurrency(currency);
        return fmt.format(toMajorUnits());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof Money money)) {
            return false;
        }
        return minorUnits == money.minorUnits && currency.equals(money.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(minorUnits, currency);
    }

    @Override
    public String toString() {
        return currency.getCurrencyCode() + " " + toMajorUnits().toPlainString();
    }
}
