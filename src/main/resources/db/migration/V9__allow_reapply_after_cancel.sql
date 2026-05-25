DROP INDEX IF EXISTS uq_application_active;

CREATE UNIQUE INDEX uq_application_active
    ON applications (scholarship_id, student_id)
    WHERE deleted_at IS NULL AND status <> 'CANCELLED';
