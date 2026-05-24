ALTER TABLE application_documents
    ALTER COLUMN requirement_id DROP NOT NULL;

ALTER TABLE application_documents
    ADD COLUMN doc_category VARCHAR(30) NOT NULL DEFAULT 'REQUIREMENT';

ALTER TABLE applications
    ADD COLUMN extracted_name VARCHAR(200),
    ADD COLUMN extracted_school VARCHAR(200),
    ADD COLUMN extracted_course VARCHAR(150),
    ADD COLUMN extracted_year_level VARCHAR(50),
    ADD COLUMN match_priority VARCHAR(20) NOT NULL DEFAULT 'NEEDS_REVIEW';
