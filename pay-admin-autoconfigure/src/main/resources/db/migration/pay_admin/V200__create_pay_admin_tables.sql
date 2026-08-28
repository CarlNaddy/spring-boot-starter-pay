-- spring-boot-starter-pay :: admin audit schema.
--
-- These migrations ship inside the pay-admin-autoconfigure jar. The host
-- application must add this location to its Flyway config, e.g.:
--
--   spring.flyway.locations=classpath:db/migration/pay,classpath:db/migration/pay_admin
--
-- Dialect: PostgreSQL. Versions are prefixed V200+ so they never collide with
-- the payments (V1+) or auth (V100+) migration sets when Flyway runs several
-- locations into one schema history.

CREATE TABLE pay_admin_audit_log (
    id          UUID         PRIMARY KEY,
    actor       VARCHAR(255) NOT NULL,
    action      VARCHAR(60)  NOT NULL,
    target_type VARCHAR(60)  NOT NULL,
    target_id   VARCHAR(255) NOT NULL,
    details     JSONB,
    at          TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_pay_admin_audit_log_target ON pay_admin_audit_log (target_type, target_id);
CREATE INDEX idx_pay_admin_audit_log_at ON pay_admin_audit_log (at);
