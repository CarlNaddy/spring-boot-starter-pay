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
package dev.payspring.stripe;

import static org.assertj.core.api.Assertions.assertThat;

import com.stripe.model.Charge;
import com.stripe.model.Invoice;
import com.stripe.model.PaymentIntent;
import com.stripe.model.PaymentMethod;
import com.stripe.model.Price;
import com.stripe.net.ApiResource;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.core.model.PayPaymentMethod;
import dev.payspring.core.model.PayPrice;
import java.time.Instant;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class StripeSyncMapperTest {

    private FakeRepositories repos;
    private StripeSyncMapper mapper;
    private PayCustomer customer;

    private static <T> T model(String json, Class<T> type) {
        return ApiResource.GSON.fromJson(json, type);
    }

    @BeforeEach
    void setUp() {
        repos = new FakeRepositories();
        mapper = new StripeSyncMapper(repos.customers, repos.charges, repos.subscriptions,
                repos.paymentMethods, repos.invoices, repos.prices);
        customer = new PayCustomer("User", "42", "stripe", "cus_test123");
        repos.customers.save(customer);
    }

    @Test
    void chargeFromPaymentIntentCapturesFailureDetailsAndCardSnapshot() {
        PaymentIntent intent = model("""
                {"id":"pi_fail","object":"payment_intent","status":"requires_payment_method",
                 "amount":2000,"currency":"usd","customer":"cus_test123",
                 "last_payment_error":{"code":"card_declined","decline_code":"insufficient_funds",
                   "message":"Your card has insufficient funds."},
                 "latest_charge":{"id":"ch_x","object":"charge","payment_method_details":
                   {"type":"card","card":{"brand":"visa","last4":"0341","exp_month":4,"exp_year":2031}}}}
                """, PaymentIntent.class);

        PayCharge charge = mapper.upsertCharge(intent, customer, Instant.EPOCH);

        assertThat(charge.getStatus()).isEqualTo(PayCharge.ChargeStatus.FAILED);
        assertThat(charge.getFailureCode()).isEqualTo("insufficient_funds");
        assertThat(charge.getFailureMessage()).contains("insufficient funds");
        assertThat(charge.getCardBrand()).isEqualTo("visa");
        assertThat(charge.getCardLast4()).isEqualTo("0341");
        assertThat(charge.getCardExpMonth()).isEqualTo(4);
        assertThat(charge.getLastEventAt()).isEqualTo(Instant.EPOCH);
    }

    @Test
    void chargeFromChargeObjectKeyedByPaymentIntentAndReflectsRefund() {
        Charge stripeCharge = model("""
                {"id":"ch_1","object":"charge","payment_intent":"pi_ref","customer":"cus_test123",
                 "amount":2000,"currency":"usd","status":"succeeded","amount_refunded":800}
                """, Charge.class);

        PayCharge row = mapper.upsertCharge(stripeCharge, null, Instant.EPOCH);

        assertThat(row.getProcessorId()).isEqualTo("pi_ref");
        assertThat(row.getStatus()).isEqualTo(PayCharge.ChargeStatus.PARTIALLY_REFUNDED);
        assertThat(row.getAmountRefunded()).isEqualTo(Money.of(800, "USD"));
    }

    @Test
    void unknownCustomerIsLoggedAndSkipped() {
        Invoice invoice = model(
                "{\"id\":\"in_x\",\"object\":\"invoice\",\"customer\":\"cus_unknown\",\"currency\":\"usd\","
                        + "\"amount_due\":1000,\"amount_paid\":0,\"status\":\"open\"}",
                Invoice.class);

        assertThat(mapper.upsertInvoice(invoice, null, null)).isNull();
        assertThat(repos.invoiceStore).isEmpty();
    }

    @Test
    void invoiceUpsertMirrorsAmountsAndPeriod() {
        Invoice invoice = model("""
                {"id":"in_ok","object":"invoice","customer":"cus_test123","currency":"usd",
                 "amount_due":1500,"amount_paid":1500,"status":"paid",
                 "hosted_invoice_url":"https://pay.stripe.com/i/1",
                 "period_start":1733011200,"period_end":1735689600}
                """, Invoice.class);

        PayInvoice row = mapper.upsertInvoice(invoice, null, Instant.EPOCH);

        assertThat(row.getStatus()).isEqualTo("paid");
        assertThat(row.getAmountDue()).isEqualTo(Money.of(1500, "USD"));
        assertThat(row.getPeriodEnd()).isEqualTo(Instant.ofEpochSecond(1735689600L));
        assertThat(row.getHostedInvoiceUrl()).contains("pay.stripe.com");
    }

    @Test
    void paymentMethodTypeMapsBankAccounts() {
        PaymentMethod pm = model(
                "{\"id\":\"pm_bank\",\"object\":\"payment_method\",\"type\":\"us_bank_account\","
                        + "\"customer\":\"cus_test123\"}",
                PaymentMethod.class);

        PayPaymentMethod row = mapper.upsertPaymentMethod(pm, null, null);

        assertThat(row.getType()).isEqualTo(PayPaymentMethod.PaymentMethodType.BANK_ACCOUNT);
    }

    @Test
    void priceWithoutRecurringMapsToOneTime() {
        Price price = model(
                "{\"id\":\"price_once\",\"object\":\"price\",\"unit_amount\":4999,\"currency\":\"eur\","
                        + "\"active\":true,\"product\":\"prod_1\"}",
                Price.class);

        PayPrice row = mapper.upsertPrice(price, null);

        assertThat(row.getInterval()).isEqualTo(PayPrice.PriceInterval.ONE_TIME);
        assertThat(row.getUnitAmount()).isEqualTo(Money.of(4999, "EUR"));
    }

    @Test
    void priceIntervalVariantsMap() {
        assertThat(mapper.upsertPrice(model(
                "{\"id\":\"p_d\",\"object\":\"price\",\"unit_amount\":100,\"currency\":\"usd\","
                        + "\"recurring\":{\"interval\":\"day\",\"interval_count\":2}}", Price.class), null)
                .getInterval()).isEqualTo(PayPrice.PriceInterval.DAY);
        assertThat(mapper.upsertPrice(model(
                "{\"id\":\"p_w\",\"object\":\"price\",\"unit_amount\":100,\"currency\":\"usd\","
                        + "\"recurring\":{\"interval\":\"week\"}}", Price.class), null)
                .getInterval()).isEqualTo(PayPrice.PriceInterval.WEEK);
        assertThat(mapper.upsertPrice(model(
                "{\"id\":\"p_y\",\"object\":\"price\",\"unit_amount\":100,\"currency\":\"usd\","
                        + "\"recurring\":{\"interval\":\"year\"}}", Price.class), null)
                .getInterval()).isEqualTo(PayPrice.PriceInterval.YEAR);
    }
}
