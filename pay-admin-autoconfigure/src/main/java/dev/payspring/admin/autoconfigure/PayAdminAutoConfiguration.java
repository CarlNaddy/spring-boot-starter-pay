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
package dev.payspring.admin.autoconfigure;

import dev.payspring.admin.PayAdminSettings;
import dev.payspring.admin.action.AdminActionService;
import dev.payspring.admin.audit.AdminAuditService;
import dev.payspring.admin.audit.PayAdminAuditLogRepository;
import dev.payspring.admin.dashboard.AdminDashboardService;
import dev.payspring.admin.view.AdminChargeViewService;
import dev.payspring.admin.view.AdminCustomerViewService;
import dev.payspring.admin.view.AdminInvoiceViewService;
import dev.payspring.admin.view.AdminSubscriptionViewService;
import dev.payspring.admin.view.AdminWebhookViewService;
import dev.payspring.admin.web.AdminActionController;
import dev.payspring.admin.web.AdminController;
import dev.payspring.admin.web.AdminExceptionHandler;
import dev.payspring.admin.web.AdminModelAttributes;
import dev.payspring.autoconfigure.PayAutoConfiguration;
import dev.payspring.core.event.PayEventDispatcher;
import dev.payspring.core.processor.PaymentProcessorRegistry;
import dev.payspring.core.repository.PayChargeRepository;
import dev.payspring.core.repository.PayCustomerRepository;
import dev.payspring.core.repository.PayInvoiceRepository;
import dev.payspring.core.repository.PayPaymentMethodRepository;
import dev.payspring.core.repository.PayPriceRepository;
import dev.payspring.core.repository.PaySubscriptionRepository;
import dev.payspring.core.repository.PayWebhookEventLogRepository;
import dev.payspring.core.sync.PayStateSynchronizer;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.autoconfigure.domain.EntityScan;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.web.servlet.DispatcherServlet;
import org.thymeleaf.spring6.SpringTemplateEngine;

/**
 * Wires the {@code pay-admin} UI — view services, the action service, the audit
 * store, the MVC controllers, and the {@code pay_admin_audit_log} entity/repository.
 * All beans are {@code @ConditionalOnMissingBean}, so a host app can override any
 * one. The path-scoped {@code SecurityFilterChain} is in
 * {@link PayAdminSecurityAutoConfiguration}.
 *
 * <p>Opt-in: present only when {@code pay-admin-autoconfigure} is on the classpath,
 * and can be turned off entirely with {@code pay.admin.enabled=false}.</p>
 */
@AutoConfiguration(after = PayAutoConfiguration.class)
@ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
@ConditionalOnClass({SpringTemplateEngine.class, DispatcherServlet.class})
@ConditionalOnProperty(prefix = "pay.admin", name = "enabled", havingValue = "true", matchIfMissing = true)
@EnableConfigurationProperties(PayAdminProperties.class)
@EntityScan("dev.payspring.admin.audit")
@EnableJpaRepositories("dev.payspring.admin.audit")
public class PayAdminAutoConfiguration {

    private static final Logger log = LoggerFactory.getLogger(PayAdminAutoConfiguration.class);

    public PayAdminAutoConfiguration(PayAdminProperties properties) {
        log.info("Pay admin UI mounted at '{}' — requires authority '{}'{}",
                properties.getPath(), properties.getRequiredAuthority(),
                properties.isReadOnly() ? " (read-only)" : "");
    }

    @Bean
    @ConditionalOnMissingBean
    public PayAdminSettings payAdminSettings(PayAdminProperties properties) {
        return properties.toSettings();
    }

    // --- audit -----------------------------------------------------------

    @Bean
    @ConditionalOnMissingBean
    public AdminAuditService adminAuditService(PayAdminAuditLogRepository repository) {
        return new AdminAuditService(repository);
    }

    // --- read views ----------------------------------------------------

    @Bean
    @ConditionalOnMissingBean
    public AdminDashboardService adminDashboardService(PaySubscriptionRepository subscriptions,
            PayPriceRepository prices, PayChargeRepository charges, PayWebhookEventLogRepository webhookLog) {
        return new AdminDashboardService(subscriptions, prices, charges, webhookLog);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminCustomerViewService adminCustomerViewService(PayCustomerRepository customers,
            PaySubscriptionRepository subscriptions, PayChargeRepository charges,
            PayPaymentMethodRepository paymentMethods, PayInvoiceRepository invoices) {
        return new AdminCustomerViewService(customers, subscriptions, charges, paymentMethods, invoices);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminSubscriptionViewService adminSubscriptionViewService(PaySubscriptionRepository subscriptions) {
        return new AdminSubscriptionViewService(subscriptions);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminChargeViewService adminChargeViewService(PayChargeRepository charges) {
        return new AdminChargeViewService(charges);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminInvoiceViewService adminInvoiceViewService(PayInvoiceRepository invoices) {
        return new AdminInvoiceViewService(invoices);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminWebhookViewService adminWebhookViewService(PayWebhookEventLogRepository webhookLog) {
        return new AdminWebhookViewService(webhookLog);
    }

    // --- actions -----------------------------------------------------

    @Bean
    @ConditionalOnMissingBean
    public AdminActionService adminActionService(PaymentProcessorRegistry registry,
            PayChargeRepository charges, PaySubscriptionRepository subscriptions,
            PayWebhookEventLogRepository webhookLog, PayStateSynchronizer synchronizer,
            PayEventDispatcher dispatcher, AdminAuditService audit, PayAdminSettings settings) {
        return new AdminActionService(registry, charges, subscriptions, webhookLog, synchronizer,
                dispatcher, audit, settings);
    }

    // --- MVC -------------------------------------------------------

    @Bean
    @ConditionalOnMissingBean
    public AdminController payAdminController(PayAdminSettings settings, AdminDashboardService dashboard,
            AdminCustomerViewService customers, AdminSubscriptionViewService subscriptions,
            AdminChargeViewService charges, AdminInvoiceViewService invoices,
            AdminWebhookViewService webhooks, AdminAuditService audit) {
        return new AdminController(settings, dashboard, customers, subscriptions, charges, invoices,
                webhooks, audit);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminActionController payAdminActionController(AdminActionService actions,
            PayAdminSettings settings) {
        return new AdminActionController(actions, settings);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminModelAttributes payAdminModelAttributes(PayAdminSettings settings) {
        return new AdminModelAttributes(settings);
    }

    @Bean
    @ConditionalOnMissingBean
    public AdminExceptionHandler payAdminExceptionHandler() {
        return new AdminExceptionHandler();
    }
}
