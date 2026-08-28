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

import static org.assertj.core.api.Assertions.assertThat;

import dev.payspring.core.event.PayChargeEvent;
import dev.payspring.core.event.PayInvoiceEvent;
import dev.payspring.core.event.PayWebhookEvent;
import dev.payspring.core.model.Money;
import dev.payspring.core.model.PayCharge;
import dev.payspring.core.model.PayCustomer;
import dev.payspring.core.model.PayInvoice;
import dev.payspring.mail.PayEmail;
import dev.payspring.mail.PayEmailSender;
import dev.payspring.mail.PayMailAutoConfiguration;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

class PayBillingMailTest {

    static final class CapturingSender implements PayEmailSender {
        final List<PayEmail> sent = new ArrayList<>();

        @Override
        public void send(PayEmail email) {
            sent.add(email);
        }
    }

    private final CapturingSender sender = new CapturingSender();

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                    PayMailAutoConfiguration.class, PayBillingMailAutoConfiguration.class))
            
            .withBean(PayEmailSender.class, () -> sender);

    private static PayCustomer customer(String email) {
        PayCustomer customer = new PayCustomer("User", "1", "stripe", "cus_1");
        customer.setEmail(email);
        return customer;
    }

    private static PayCharge charge(PayCustomer customer, PayCharge.ChargeStatus status) {
        PayCharge charge = new PayCharge(customer, "pi_1", Money.of(1299, "USD"), status);
        charge.setCardLast4("4242");
        return charge;
    }

    @Test
    void chargeSuccessSendsExactlyOneReceipt() {
        runner.run(context -> {
            context.publishEvent(new PayChargeEvent(this, charge(customer("ada@example.com"),
                    PayCharge.ChargeStatus.SUCCEEDED), PayWebhookEvent.Type.CHARGE_SUCCEEDED));

            assertThat(sender.sent).singleElement().satisfies(email -> {
                assertThat(email.to()).isEqualTo("ada@example.com");
                assertThat(email.textBody()).contains("12.99 USD").contains("Card ending 4242");
            });
        });
    }

    @Test
    void perTypeFlagSuppressesReceiptButRefundStillSends() {
        runner.withPropertyValues("pay.mail.receipt.enabled=false").run(context -> {
            PayCustomer c = customer("ada@example.com");
            context.publishEvent(new PayChargeEvent(this, charge(c, PayCharge.ChargeStatus.SUCCEEDED),
                    PayWebhookEvent.Type.CHARGE_SUCCEEDED));
            PayCharge refunded = charge(c, PayCharge.ChargeStatus.REFUNDED);
            refunded.applyRefund(Money.of(1299, "USD"));
            context.publishEvent(new PayChargeEvent(this, refunded, PayWebhookEvent.Type.CHARGE_REFUNDED));

            assertThat(sender.sent).hasSize(1);
            assertThat(sender.sent.get(0).subject()).containsIgnoringCase("refund");
        });
    }

    @Test
    void masterKillSwitchSuppressesEverything() {
        runner.withPropertyValues("pay.mail.enabled=false").run(context -> {
            assertThat(context).doesNotHaveBean(PayBillingMailListeners.class);
            context.publishEvent(new PayChargeEvent(this, charge(customer("ada@example.com"),
                    PayCharge.ChargeStatus.SUCCEEDED), PayWebhookEvent.Type.CHARGE_SUCCEEDED));
            assertThat(sender.sent).isEmpty();
        });
    }

    @Test
    void missingRecipientSkipsWithoutError() {
        runner.run(context -> {
            context.publishEvent(new PayChargeEvent(this, charge(customer(null),
                    PayCharge.ChargeStatus.SUCCEEDED), PayWebhookEvent.Type.CHARGE_SUCCEEDED));
            assertThat(sender.sent).isEmpty();
        });
    }

    @Test
    void invoicePaymentFailedEmailCarriesTheHostedAuthenticationUrl() {
        runner.run(context -> {
            PayInvoice invoice = new PayInvoice(customer("ada@example.com"), "in_1", "open",
                    Money.of(1299, "USD"), Money.of(0, "USD"));
            invoice.setHostedInvoiceUrl("https://pay.stripe.com/invoice/in_1/auth");
            context.publishEvent(new PayInvoiceEvent(this, invoice,
                    PayWebhookEvent.Type.INVOICE_PAYMENT_FAILED));

            assertThat(sender.sent).singleElement().satisfies(email -> assertThat(email.textBody())
                    .contains("https://pay.stripe.com/invoice/in_1/auth"));
        });
    }

    @Test
    void customResolverRedirectsTheRecipient() {
        runner.withBean(PayBillingRecipientResolver.class,
                        () -> (PayBillingRecipientResolver) c -> java.util.Optional.of("billing@team.example"))
                .run(context -> {
                    context.publishEvent(new PayChargeEvent(this, charge(customer("ada@example.com"),
                            PayCharge.ChargeStatus.SUCCEEDED), PayWebhookEvent.Type.CHARGE_SUCCEEDED));
                    assertThat(sender.sent).singleElement()
                            .satisfies(email -> assertThat(email.to()).isEqualTo("billing@team.example"));
                });
    }
}
