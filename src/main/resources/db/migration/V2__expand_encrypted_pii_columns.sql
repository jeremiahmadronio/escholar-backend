-- =============================================================================
-- Expand PII columns to hold AES-256-GCM Base64 ciphertext
-- =============================================================================

ALTER TABLE users
    ALTER COLUMN recovery_email TYPE VARCHAR(512);

ALTER TABLE student_profiles
    ALTER COLUMN birthdate TYPE VARCHAR(255) USING birthdate::TEXT,
    ALTER COLUMN contact_no TYPE VARCHAR(255),
    ALTER COLUMN street TYPE VARCHAR(512);

ALTER TABLE provider_profiles
    ALTER COLUMN registration_no TYPE VARCHAR(255),
    ALTER COLUMN tin TYPE VARCHAR(255),
    ALTER COLUMN street TYPE VARCHAR(512),
    ALTER COLUMN contact_phone TYPE VARCHAR(255);
