-- Credentials for association accounts (M3.1). No account can log in until the operator sets an
-- initial password with the resetPassword Gradle task.
ALTER TABLE association
    ADD COLUMN password_hash        VARCHAR(100),
    ADD COLUMN enabled              BOOLEAN DEFAULT TRUE NOT NULL,
    ADD COLUMN must_change_password BOOLEAN DEFAULT TRUE NOT NULL,
    ADD COLUMN password_expires_at  TIMESTAMPTZ;

-- Emails are stored in lowercase, so lookups and uniqueness don't depend on how they were typed.
UPDATE association
SET email = lower(email)
WHERE email <> lower(email);

ALTER TABLE association
    ADD CONSTRAINT chk_association_email_lowercase CHECK (email = lower(email));

UPDATE adoption_application
SET applicant_email = lower(applicant_email)
WHERE applicant_email <> lower(applicant_email);

ALTER TABLE adoption_application
    ADD CONSTRAINT chk_application_email_lowercase CHECK (applicant_email = lower(applicant_email));
