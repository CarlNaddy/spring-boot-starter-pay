package dev.payspring.core.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * Immutable money value object. Stores the amount in the smallest currency unit
 * (cents) internally to avoid floating point drift, same approach Pay/Stripe take.
 */
public final class Money {

    private final long cents;
    private final Currency currency;

    private Money(long cents, Currency currency) {
        this.cents = cents;
        this.currency = currency;
    }

    public static Money ofCents(long cents, String currencyCode) {
        return new Money(cents, Currency.getInstance(currencyCode.toUpperCase()));
    }

    public static Money of(BigDecimal amount, String currencyCode) {
        Currency currency = Currency.getInstance(currencyCode.toUpperCase());
        long cents = amount
                .movePointRight(currency.getDefaultFractionDigits())
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact();
        return new Money(cents, currency);
    }

    public long cents() {
        return cents;
    }

    public Currency currency() {
        return currency;
    }

    public BigDecimal toDecimal() {
        return BigDecimal.valueOf(cents, currency.getDefaultFractionDigits());
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Money money)) return false;
        return cents == money.cents && currency.equals(money.currency);
    }

    @Override
    public int hashCode() {
        return Objects.hash(cents, currency);
    }

    @Override
    public String toString() {
        return toDecimal() + " " + currency.getCurrencyCode();
    }
}
