-- Requires the host app's Flyway config to include this location, e.g.:
--   spring.flyway.locations=classpath:db/migration,classpath:db/migration/pay

CREATE TABLE pay_customers (
    id                        UUID PRIMARY KEY,
    owner_type                VARCHAR(255) NOT NULL,
    owner_id                  VARCHAR(255) NOT NULL,
    processor                 VARCHAR(50)  NOT NULL,
    processor_id              VARCHAR(255) NOT NULL,
    default_payment_method_id VARCHAR(255),
    created_at                TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE INDEX idx_pay_customers_owner ON pay_customers (owner_type, owner_id);
CREATE UNIQUE INDEX idx_pay_customers_processor_id ON pay_customers (processor, processor_id);

CREATE TABLE pay_charges (
    id                    UUID PRIMARY KEY,
    pay_customer_id       UUID         NOT NULL REFERENCES pay_customers (id),
    processor_id          VARCHAR(255) NOT NULL,
    amount_cents          BIGINT       NOT NULL,
    currency              VARCHAR(3)   NOT NULL,
    amount_refunded_cents BIGINT       NOT NULL DEFAULT 0,
    status                VARCHAR(30)  NOT NULL,
    created_at            TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_charges_processor_id ON pay_charges (processor_id);

CREATE TABLE pay_subscriptions (
    id                   UUID PRIMARY KEY,
    pay_customer_id      UUID         NOT NULL REFERENCES pay_customers (id),
    processor_id         VARCHAR(255) NOT NULL,
    price_id             VARCHAR(255) NOT NULL,
    name                 VARCHAR(255) NOT NULL,
    status               VARCHAR(30)  NOT NULL,
    current_period_end   TIMESTAMP,
    trial_ends_at        TIMESTAMP,
    ended_at             TIMESTAMP,
    cancel_at_period_end BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at           TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_subscriptions_processor_id ON pay_subscriptions (processor_id);
