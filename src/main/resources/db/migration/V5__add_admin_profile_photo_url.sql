ALTER TABLE admin_profiles
    ADD COLUMN IF NOT EXISTS photo_url VARCHAR(255);
