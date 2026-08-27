-- Include this location too, e.g.:
--   spring.flyway.locations=classpath:db/migration,classpath:db/migration/pay,classpath:db/migration/pay_auth

CREATE TABLE pay_users (
    id             UUID PRIMARY KEY,
    email          VARCHAR(255) NOT NULL,
    password_hash  VARCHAR(255),
    email_verified BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at     TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX idx_pay_users_email ON pay_users (email);

CREATE TABLE pay_user_roles (
    pay_user_id UUID         NOT NULL REFERENCES pay_users (id),
    role        VARCHAR(50)  NOT NULL,
    PRIMARY KEY (pay_user_id, role)
);

CREATE TABLE pay_oauth_identities (
    id                UUID PRIMARY KEY,
    pay_user_id       UUID         NOT NULL REFERENCES pay_users (id),
    provider          VARCHAR(50)  NOT NULL,
    provider_user_id  VARCHAR(255) NOT NULL,
    email             VARCHAR(255),
    linked_at         TIMESTAMP    NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uk_pay_oauth_provider_subject ON pay_oauth_identities (provider, provider_user_id);
