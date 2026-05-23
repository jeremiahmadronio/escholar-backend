CREATE TABLE saved_scholarships (
    id             BIGSERIAL PRIMARY KEY,
    student_id     BIGINT    NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    scholarship_id BIGINT    NOT NULL REFERENCES scholarships (id) ON DELETE CASCADE,
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_saved_scholarship_student UNIQUE (student_id, scholarship_id)
);

CREATE INDEX idx_saved_scholarships_student_id ON saved_scholarships (student_id);
