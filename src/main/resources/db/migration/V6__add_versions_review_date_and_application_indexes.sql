-- Optimistic locking: every update checks and increments the row's version,
-- so two requests that read the same row can't both write it.
ALTER TABLE animal
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE adoption_application
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- When an application was approved or rejected (NULL while it's pending).
ALTER TABLE adoption_application
    ADD COLUMN reviewed_at TIMESTAMPTZ;

-- Existing reviewed applications: their status change was their only update,
-- so updated_at is when they were reviewed.
UPDATE adoption_application
SET reviewed_at = updated_at
WHERE status <> 'PENDING';

-- Postgres doesn't index foreign keys on its own; every lookup filters by animal and often by status.
CREATE INDEX idx_application_animal_status
    ON adoption_application (animal_id, status);

-- At most one PENDING application per email and animal (case-insensitive).
-- The service checks this first with a clear message; the index also stops two simultaneous requests.
CREATE UNIQUE INDEX uq_application_pending_email
    ON adoption_application (animal_id, lower(applicant_email))
    WHERE status = 'PENDING';
