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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import dev.payspring.core.exception.CurrencyMismatchException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Locale;
import java.util.stream.LongStream;
import org.junit.jupiter.api.Test;

class MoneyTest {

    @Test
    void factories() {
        assertThat(Money.of(1299, "usd").minorUnits()).isEqualTo(1299);
        assertThat(Money.ofCents(500, "USD")).isEqualTo(Money.of(500, "USD"));
        assertThat(Money.of(500, Currency.getInstance("USD")).currency().getCurrencyCode()).isEqualTo("USD");
        assertThat(Money.of(new BigDecimal("12.99"), "USD").minorUnits()).isEqualTo(1299);
        assertThat(Money.of(new BigDecimal("1000"), "JPY").minorUnits()).isEqualTo(1000);
        assertThat(Money.zero("EUR").isZero()).isTrue();
        assertThat(Money.zero(Currency.getInstance("EUR")).isZero()).isTrue();
    }

    @Test
    void unknownCurrencyRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.of(100, "XYZ"));
        assertThatIllegalArgumentException().isThrownBy(() -> Money.zero("nope"));
    }

    @Test
    void arithmetic() {
        Money a = Money.of(500, "USD");
        Money b = Money.of(250, "USD");
        assertThat(a.plus(b)).isEqualTo(Money.of(750, "USD"));
        assertThat(a.minus(b)).isEqualTo(Money.of(250, "USD"));
        assertThat(a.multiply(3)).isEqualTo(Money.of(1500, "USD"));
        assertThat(a.multiply(new BigDecimal("0.1"), RoundingMode.HALF_UP)).isEqualTo(Money.of(50, "USD"));
        assertThat(a.negate()).isEqualTo(Money.of(-500, "USD"));
        assertThat(Money.of(-500, "USD").abs()).isEqualTo(a);
        assertThat(a.abs()).isSameAs(a);
        assertThat(a.isPositive()).isTrue();
        assertThat(Money.of(-1, "USD").isNegative()).isTrue();
    }

    @Test
    void crossCurrencyCombinationRejected() {
        Money usd = Money.of(500, "USD");
        Money eur = Money.of(250, "EUR");
        assertThatExceptionOfType(CurrencyMismatchException.class).isThrownBy(() -> usd.plus(eur));
        assertThatExceptionOfType(CurrencyMismatchException.class).isThrownBy(() -> usd.minus(eur));
        assertThatExceptionOfType(CurrencyMismatchException.class).isThrownBy(() -> usd.compareTo(eur));
    }

    @Test
    void allocateIsRemainderless() {
        Money[] parts = Money.of(1000, "USD").allocate(3);
        assertThat(parts).containsExactly(Money.of(334, "USD"), Money.of(333, "USD"), Money.of(333, "USD"));
        assertThat(sum(parts)).isEqualTo(1000);
    }

    @Test
    void allocateByRatios() {
        Money[] parts = Money.of(1000, "USD").allocate(1, 1, 2);
        assertThat(sum(parts)).isEqualTo(1000);
        assertThat(parts[2].minorUnits()).isGreaterThanOrEqualTo(parts[0].minorUnits());
    }

    @Test
    void allocateExactForZeroDecimalAndThreeDecimalCurrencies() {
        assertThat(sum(Money.of(1000, "JPY").allocate(3))).isEqualTo(1000);
        assertThat(sum(Money.of(1000, "BHD").allocate(7))).isEqualTo(1000);
        assertThat(sum(Money.of(-1000, "USD").allocate(3))).isEqualTo(-1000);
    }

    @Test
    void allocateArgumentValidation() {
        assertThatIllegalArgumentException().isThrownBy(() -> Money.of(10, "USD").allocate(0));
        assertThatIllegalArgumentException().isThrownBy(() -> Money.of(10, "USD").allocate(new long[0]));
        assertThatIllegalArgumentException().isThrownBy(() -> Money.of(10, "USD").allocate(0, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> Money.of(10, "USD").allocate(1, -1));
    }

    @Test
    void currencyExponentAwareMajorUnits() {
        assertThat(Money.of(1299, "USD").toMajorUnits()).isEqualByComparingTo("12.99");
        assertThat(Money.of(1000, "JPY").toMajorUnits()).isEqualByComparingTo("1000");
        assertThat(Money.of(1234, "BHD").toMajorUnits()).isEqualByComparingTo("1.234");
    }

    @Test
    void formatAndToString() {
        assertThat(Money.of(1299, "USD").format(Locale.US)).contains("12.99");
        assertThat(Money.of(1000, "JPY").format(Locale.JAPAN)).contains("1,000");
        assertThat(Money.of(1299, "USD")).hasToString("USD 12.99");
    }

    @Test
    void equalityAndComparison() {
        assertThat(Money.of(100, "USD")).isEqualTo(Money.of(100, "USD")).hasSameHashCodeAs(Money.of(100, "USD"));
        assertThat(Money.of(100, "USD")).isNotEqualTo(Money.of(100, "EUR")).isNotEqualTo("100 USD");
        assertThat(Money.of(100, "USD")).isEqualByComparingTo(Money.of(100, "USD"));
        assertThat(Money.of(50, "USD")).isLessThan(Money.of(100, "USD"));
    }

    private static long sum(Money[] parts) {
        return LongStream.range(0, parts.length).map(i -> parts[(int) i].minorUnits()).sum();
    }
}
