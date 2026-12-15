-- Second login factor: a TOTP secret (RFC 6238) per association, encrypted by the app (AES-256-GCM,
-- key in TOTP_ENCRYPTION_KEY), so a copy of the database alone can't produce codes.
ALTER TABLE association
    ADD COLUMN totp_secret_encrypted VARCHAR(200),
    -- False while enrolment is pending (secret shown, first code not yet confirmed).
    ADD COLUMN totp_confirmed        BOOLEAN DEFAULT FALSE NOT NULL,
    -- The last 30-second step whose code was accepted: a code is accepted only for a later step (used once).
    ADD COLUMN totp_last_used_step   BIGINT;
