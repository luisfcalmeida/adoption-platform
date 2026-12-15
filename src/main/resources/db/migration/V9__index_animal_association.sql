-- Each association's own animals (GET /api/me/animals, ordered by id) and applications (joined through animal).
-- Postgres doesn't index foreign keys on its own.
CREATE INDEX idx_animal_association ON animal (association_id, id);
