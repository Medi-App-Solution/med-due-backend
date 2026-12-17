-- medications becomes the official catalog only. An entry stores its own name and, when its GTIN is known,
-- a link to the catalog. Before, every entry added a row without a GTIN to the shared catalog.

-- The migration is not a change by the user, so updated_at stays as it is.
ALTER TABLE medication_user DISABLE TRIGGER medication_user_set_updated_at;

ALTER TABLE medication_user
    ADD COLUMN name VARCHAR(255),
    ALTER COLUMN medication_id DROP NOT NULL,
    -- Two packs of the same medication can have the same date.
    DROP CONSTRAINT medication_user_unique_entry;

UPDATE medication_user
SET name = medications.name,
    medication_id = CASE WHEN medications.gtin IS NULL THEN NULL ELSE medications.id END
FROM medications
WHERE medications.id = medication_user.medication_id;

ALTER TABLE medication_user
    ALTER COLUMN name SET NOT NULL,
    ADD CONSTRAINT medication_user_name_not_blank CHECK (btrim(name) <> '');

ALTER TABLE medication_user ENABLE TRIGGER medication_user_set_updated_at;

DELETE FROM medications WHERE gtin IS NULL;

ALTER TABLE medications ALTER COLUMN gtin SET NOT NULL;
