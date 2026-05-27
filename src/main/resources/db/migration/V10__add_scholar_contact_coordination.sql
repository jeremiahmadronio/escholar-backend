ALTER TABLE applications
    ADD COLUMN IF NOT EXISTS provider_notice TEXT,
    ADD COLUMN IF NOT EXISTS provider_notice_sent_at TIMESTAMP,
    ADD COLUMN IF NOT EXISTS scholar_contact_number VARCHAR(50),
    ADD COLUMN IF NOT EXISTS scholar_contact_channel VARCHAR(120),
    ADD COLUMN IF NOT EXISTS scholar_contact_notes VARCHAR(500),
    ADD COLUMN IF NOT EXISTS scholar_contact_submitted_at TIMESTAMP;
