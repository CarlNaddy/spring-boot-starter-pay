-- spring-boot-starter-pay :: auth schema.
--
-- These migrations ship inside the pay-auth-autoconfigure jar. Add the location
-- to the host application's Flyway config, e.g.:
--
--   spring.flyway.locations=classpath:db/migration,classpath:db/migration/pay,classpath:db/migration/pay_auth
--
-- Flyway shares one version namespace across every configured location, so the
-- starters use disjoint version bands: payments V1..V99, auth V100..V199,
-- admin V200..V299.
--
-- Dialect: PostgreSQL. Verification and password-reset tokens are stored as-is
-- in v1 (single-use, short TTL); hashing at rest is a v1.1 change that keeps the
-- same columns.

CREATE TABLE pay_users (
    id                             UUID         PRIMARY KEY,
    email                          VARCHAR(320) NOT NULL,
    name                           VARCHAR(255),
    password_hash                  VARCHAR(255),
    email_verified                 BOOLEAN      NOT NULL DEFAULT FALSE,
    failed_login_attempts          INTEGER      NOT NULL DEFAULT 0,
    last_failed_login_at           TIMESTAMPTZ,
    locked_until                   TIMESTAMPTZ,
    email_verification_token       VARCHAR(255),
    email_verification_expires_at  TIMESTAMPTZ,
    email_verification_sent_at     TIMESTAMPTZ,
    password_reset_token           VARCHAR(255),
    password_reset_expires_at      TIMESTAMPTZ,
    created_at                     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE pay_user_roles (
    pay_user_id UUID        NOT NULL REFERENCES pay_users (id) ON DELETE CASCADE,
    role        VARCHAR(64) NOT NULL,
    PRIMARY KEY (pay_user_id, role)
);

CREATE TABLE pay_oauth_identities (
    id               UUID         PRIMARY KEY,
    pay_user_id      UUID         NOT NULL REFERENCES pay_users (id) ON DELETE CASCADE,
    provider         VARCHAR(64)  NOT NULL,
    provider_user_id VARCHAR(255) NOT NULL,
    email            VARCHAR(320),
    linked_at        TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uk_pay_oauth_provider_subject
    ON pay_oauth_identities (provider, provider_user_id);
CREATE INDEX idx_pay_oauth_identities_user ON pay_oauth_identities (pay_user_id);

CREATE TABLE pay_teams (
    id            UUID         PRIMARY KEY,
    name          VARCHAR(255) NOT NULL,
    owner_user_id UUID         NOT NULL REFERENCES pay_users (id) ON DELETE RESTRICT,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_pay_teams_owner ON pay_teams (owner_user_id);

CREATE TABLE pay_team_memberships (
    id          UUID        PRIMARY KEY,
    pay_team_id UUID        NOT NULL REFERENCES pay_teams (id) ON DELETE CASCADE,
    pay_user_id UUID        NOT NULL REFERENCES pay_users (id) ON DELETE CASCADE,
    role        VARCHAR(10) NOT NULL,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE UNIQUE INDEX uk_pay_team_membership ON pay_team_memberships (pay_team_id, pay_user_id);
CREATE INDEX idx_pay_team_memberships_user ON pay_team_memberships (pay_user_id);
