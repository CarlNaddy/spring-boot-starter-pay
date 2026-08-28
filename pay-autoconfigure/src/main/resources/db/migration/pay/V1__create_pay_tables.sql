-- spring-boot-starter-pay :: payments schema (SPEC §2.1).
--
-- These migrations ship inside the pay-autoconfigure jar. The host application
-- must add this location to its Flyway config, e.g.:
--
--   spring.flyway.locations=classpath:db/migration,classpath:db/migration/pay
--
-- Dialect: PostgreSQL. To target another database, copy this file into your own
-- migration set and adjust `jsonb` -> `json`/`text` and `timestamptz` -> your
-- timestamp type; nothing else here is Postgres-specific.

CREATE TABLE pay_customers (
    id                        UUID         PRIMARY KEY,
    owner_type                VARCHAR(255) NOT NULL,
    owner_id                  VARCHAR(255) NOT NULL,
    processor                 VARCHAR(50)  NOT NULL,
    processor_id              VARCHAR(255) NOT NULL,
    email                     VARCHAR(320),
    name                      VARCHAR(255),
    currency                  VARCHAR(3),
    default_payment_method_id VARCHAR(255),
    metadata                  JSONB,
    last_event_at             TIMESTAMPTZ,
    created_at                TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_pay_customers_owner ON pay_customers (owner_type, owner_id);
CREATE UNIQUE INDEX idx_pay_customers_processor_id ON pay_customers (processor, processor_id);

CREATE TABLE pay_payment_methods (
    id              UUID         PRIMARY KEY,
    pay_customer_id UUID         NOT NULL REFERENCES pay_customers (id) ON DELETE CASCADE,
    processor       VARCHAR(50)  NOT NULL,
    processor_id    VARCHAR(255) NOT NULL,
    type            VARCHAR(20)  NOT NULL DEFAULT 'CARD',
    brand           VARCHAR(50),
    last4           VARCHAR(4),
    exp_month       INTEGER,
    exp_year        INTEGER,
    is_default      BOOLEAN      NOT NULL DEFAULT FALSE,
    last_event_at   TIMESTAMPTZ,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_payment_methods_processor_id ON pay_payment_methods (processor_id);
CREATE INDEX idx_pay_payment_methods_customer ON pay_payment_methods (pay_customer_id);

CREATE TABLE pay_charges (
    id                    UUID         PRIMARY KEY,
    pay_customer_id       UUID         NOT NULL REFERENCES pay_customers (id) ON DELETE RESTRICT,
    payment_method_id     UUID         REFERENCES pay_payment_methods (id) ON DELETE SET NULL,
    processor_id          VARCHAR(255) NOT NULL,
    amount_cents          BIGINT       NOT NULL,
    amount_refunded_cents BIGINT       NOT NULL DEFAULT 0,
    currency              VARCHAR(3)   NOT NULL,
    status                VARCHAR(30)  NOT NULL,
    failure_code          VARCHAR(255),
    failure_message       VARCHAR(1024),
    card_brand            VARCHAR(50),
    card_last4            VARCHAR(4),
    card_exp_month        INTEGER,
    card_exp_year         INTEGER,
    metadata              JSONB,
    last_event_at         TIMESTAMPTZ,
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_charges_processor_id ON pay_charges (processor_id);
CREATE INDEX idx_pay_charges_customer ON pay_charges (pay_customer_id);

CREATE TABLE pay_subscriptions (
    id                   UUID         PRIMARY KEY,
    pay_customer_id      UUID         NOT NULL REFERENCES pay_customers (id) ON DELETE RESTRICT,
    processor_id         VARCHAR(255) NOT NULL,
    price_id             VARCHAR(255) NOT NULL,
    name                 VARCHAR(255) NOT NULL,
    quantity             BIGINT       NOT NULL DEFAULT 1,
    status               VARCHAR(30)  NOT NULL,
    current_period_start TIMESTAMPTZ,
    current_period_end   TIMESTAMPTZ,
    trial_ends_at        TIMESTAMPTZ,
    ended_at             TIMESTAMPTZ,
    cancel_at_period_end BOOLEAN      NOT NULL DEFAULT FALSE,
    last_event_at        TIMESTAMPTZ,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_subscriptions_processor_id ON pay_subscriptions (processor_id);
CREATE INDEX idx_pay_subscriptions_customer ON pay_subscriptions (pay_customer_id);

CREATE TABLE pay_invoices (
    id                  UUID         PRIMARY KEY,
    pay_customer_id     UUID         NOT NULL REFERENCES pay_customers (id) ON DELETE RESTRICT,
    pay_subscription_id UUID         REFERENCES pay_subscriptions (id) ON DELETE SET NULL,
    processor_id        VARCHAR(255) NOT NULL,
    status              VARCHAR(50)  NOT NULL,
    amount_due_cents    BIGINT       NOT NULL,
    amount_paid_cents   BIGINT       NOT NULL DEFAULT 0,
    currency            VARCHAR(3)   NOT NULL,
    hosted_invoice_url  VARCHAR(1024),
    period_start        TIMESTAMPTZ,
    period_end          TIMESTAMPTZ,
    last_event_at       TIMESTAMPTZ,
    created_at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_invoices_processor_id ON pay_invoices (processor_id);
CREATE INDEX idx_pay_invoices_customer ON pay_invoices (pay_customer_id);

CREATE TABLE pay_prices (
    id                UUID         PRIMARY KEY,
    processor         VARCHAR(50)  NOT NULL,
    processor_id      VARCHAR(255) NOT NULL,
    product_id        VARCHAR(255),
    unit_amount_cents BIGINT       NOT NULL,
    currency          VARCHAR(3)   NOT NULL,
    interval          VARCHAR(10)  NOT NULL DEFAULT 'MONTH',
    interval_count    INTEGER      NOT NULL DEFAULT 1,
    nickname          VARCHAR(255),
    active            BOOLEAN      NOT NULL DEFAULT TRUE,
    last_event_at     TIMESTAMPTZ,
    synced_at         TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_prices_processor_id ON pay_prices (processor, processor_id);

CREATE TABLE pay_webhook_event_log (
    id                 UUID         PRIMARY KEY,
    processor          VARCHAR(50)  NOT NULL,
    processor_event_id VARCHAR(255) NOT NULL,
    type               VARCHAR(255) NOT NULL,
    payload            JSONB,
    received_at        TIMESTAMPTZ  NOT NULL DEFAULT now(),
    processed_at       TIMESTAMPTZ,
    synced_at          TIMESTAMPTZ
);

CREATE UNIQUE INDEX idx_pay_webhook_event_log_event
    ON pay_webhook_event_log (processor, processor_event_id);
