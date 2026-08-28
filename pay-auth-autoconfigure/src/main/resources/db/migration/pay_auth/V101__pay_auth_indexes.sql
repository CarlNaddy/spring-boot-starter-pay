-- Uniqueness constraints for pay_users that need expression / partial indexes.

-- Case-insensitive unique email.
CREATE UNIQUE INDEX uk_pay_users_email_ci ON pay_users (lower(email));

-- Single-use tokens: unique only among the rows that currently hold one.
CREATE UNIQUE INDEX uk_pay_users_email_verification_token
    ON pay_users (email_verification_token)
    WHERE email_verification_token IS NOT NULL;

CREATE UNIQUE INDEX uk_pay_users_password_reset_token
    ON pay_users (password_reset_token)
    WHERE password_reset_token IS NOT NULL;

CREATE INDEX idx_pay_users_locked_until ON pay_users (locked_until)
    WHERE locked_until IS NOT NULL;
