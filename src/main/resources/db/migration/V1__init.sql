-- =============================================================================
-- E-Scholarship System - Initial Database Schema (PostgreSQL)
-- =============================================================================

-- 1. Auth & Users
CREATE TABLE users (
    id              BIGSERIAL PRIMARY KEY,
    username        VARCHAR(50),
    email           VARCHAR(255) NOT NULL,
    recovery_email  VARCHAR(255),
    role            VARCHAR(20)  NOT NULL,
    status          VARCHAR(20)  NOT NULL DEFAULT 'ACTIVE',
    status_remarks  VARCHAR(255),
    email_verified  BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    mfa_enabled     BOOLEAN,
    last_login_at   TIMESTAMP,
    delete_stage    VARCHAR(20)  NOT NULL DEFAULT 'NONE',
    deleted_at      TIMESTAMP,
    purged_at       TIMESTAMP
);

CREATE INDEX idx_users_role ON users (role);
CREATE INDEX idx_users_status ON users (status);
CREATE INDEX idx_users_delete_stage ON users (delete_stage);
CREATE UNIQUE INDEX uq_users_email_active ON users (LOWER(email)) WHERE deleted_at IS NULL;
CREATE UNIQUE INDEX uq_users_username_active ON users (LOWER(username)) WHERE username IS NOT NULL AND deleted_at IS NULL;

CREATE TABLE user_credentials (
    user_id                  BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    password_hash            VARCHAR(255) NOT NULL,
    must_change_password     BOOLEAN      NOT NULL DEFAULT FALSE,
    temp_password_expires_at TIMESTAMP,
    password_changed_at      TIMESTAMP,
    failed_login_attempts    INTEGER      NOT NULL DEFAULT 0,
    locked_until             TIMESTAMP,
    updated_at               TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by               BIGINT REFERENCES users (id)
);

CREATE TABLE user_oauth_accounts (
    id               BIGSERIAL PRIMARY KEY,
    user_id          BIGINT       NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    provider         VARCHAR(20)  NOT NULL DEFAULT 'GOOGLE',
    provider_user_id VARCHAR(255) NOT NULL,
    created_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_oauth_provider_user UNIQUE (provider, provider_user_id)
);

CREATE INDEX idx_user_oauth_accounts_user_id ON user_oauth_accounts (user_id);

CREATE TABLE refresh_tokens (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT      NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    family_id   UUID        NOT NULL,
    expires_at  TIMESTAMP   NOT NULL,
    revoked_at  TIMESTAMP,
    replaced_by BIGINT UNIQUE REFERENCES refresh_tokens (id),
    ip_address  VARCHAR(45),
    user_agent  VARCHAR(255),
    created_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_refresh_tokens_user_id ON refresh_tokens (user_id);
CREATE INDEX idx_refresh_tokens_family_id ON refresh_tokens (family_id);
CREATE INDEX idx_refresh_tokens_expires_at ON refresh_tokens (expires_at);

-- 2. Student Profiles
CREATE TABLE student_profiles (
    user_id     BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    first_name  VARCHAR(100) NOT NULL,
    middle_name VARCHAR(100),
    last_name   VARCHAR(100) NOT NULL,
    birthdate   DATE,
    contact_no  VARCHAR(30),
    street      VARCHAR(255),
    barangay    VARCHAR(100),
    city        VARCHAR(100),
    province    VARCHAR(100),
    zip_code    VARCHAR(10),
    school      VARCHAR(200),
    course      VARCHAR(150),
    year_level  VARCHAR(20),
    gpa         NUMERIC(4, 2),
    photo_url   VARCHAR(255),
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- 3. Provider Profiles & Documents
CREATE TABLE provider_profiles (
    user_id             BIGINT PRIMARY KEY REFERENCES users (id) ON DELETE CASCADE,
    organization_name   VARCHAR(200) NOT NULL,
    organization_type   VARCHAR(50)  NOT NULL,
    parent_agency       VARCHAR(200),
    registration_no     VARCHAR(100),
    tin                 VARCHAR(30),
    street              VARCHAR(255),
    barangay            VARCHAR(100),
    city                VARCHAR(100),
    province            VARCHAR(100),
    zip_code            VARCHAR(10),
    psgc_code           VARCHAR(20),
    website             VARCHAR(255),
    description         TEXT,
    representative_name VARCHAR(150) NOT NULL,
    designation         VARCHAR(100),
    contact_phone       VARCHAR(30),
    logo_url            VARCHAR(255),
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE provider_documents (
    id                BIGSERIAL PRIMARY KEY,
    provider_id       BIGINT       NOT NULL REFERENCES provider_profiles (user_id) ON DELETE CASCADE,
    doc_type          VARCHAR(50)  NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    file_path         VARCHAR(255) NOT NULL,
    mime_type         VARCHAR(100),
    file_size_bytes   BIGINT,
    uploaded_by       BIGINT       NOT NULL REFERENCES users (id),
    expires_at        DATE,
    deleted_at        TIMESTAMP,
    deleted_by        BIGINT REFERENCES users (id),
    uploaded_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_provider_documents_provider_id ON provider_documents (provider_id);

-- 4. Scholarships
CREATE TABLE scholarships (
    id                   BIGSERIAL PRIMARY KEY,
    provider_id          BIGINT       NOT NULL REFERENCES provider_profiles (user_id) ON DELETE CASCADE,
    title                VARCHAR(200),
    description          TEXT,
    slots_available      INTEGER,
    application_start    DATE,
    application_end      DATE,
    tuition_subsidy      NUMERIC(12, 2),
    monthly_allowance    NUMERIC(12, 2),
    book_allowance       NUMERIC(12, 2),
    enforce_min_gwa      BOOLEAN      NOT NULL DEFAULT FALSE,
    min_gwa              NUMERIC(4, 2),
    max_household_income NUMERIC(12, 2),
    year_level           VARCHAR(30)  NOT NULL DEFAULT 'ANY',
    residency_type       VARCHAR(20)  NOT NULL DEFAULT 'NATIONWIDE',
    residency_psgc_code  VARCHAR(20),
    status               VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    published_at         TIMESTAMP,
    created_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at           TIMESTAMP
);

CREATE INDEX idx_scholarships_provider_id ON scholarships (provider_id);
CREATE INDEX idx_scholarships_status ON scholarships (status);
CREATE INDEX idx_scholarships_application_dates ON scholarships (application_start, application_end);

CREATE TABLE scholarship_requirements (
    id             BIGSERIAL PRIMARY KEY,
    scholarship_id BIGINT       NOT NULL REFERENCES scholarships (id) ON DELETE CASCADE,
    doc_code       VARCHAR(50),
    label          VARCHAR(150) NOT NULL,
    is_custom      BOOLEAN      NOT NULL DEFAULT FALSE,
    allowed_types  VARCHAR(100) NOT NULL DEFAULT 'PDF,IMAGE',
    max_size_mb    INTEGER      NOT NULL DEFAULT 10,
    sort_order     INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT uq_requirement_doc UNIQUE (scholarship_id, doc_code)
);

CREATE INDEX idx_scholarship_req_order ON scholarship_requirements (scholarship_id, sort_order);

CREATE TABLE scholarship_essay_prompts (
    id             BIGSERIAL PRIMARY KEY,
    scholarship_id BIGINT       NOT NULL REFERENCES scholarships (id) ON DELETE CASCADE,
    prompt         VARCHAR(500) NOT NULL,
    max_words      INTEGER      NOT NULL DEFAULT 500,
    sort_order     INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT uq_essay_order UNIQUE (scholarship_id, sort_order)
);

CREATE TABLE scholarship_target_courses (
    id             BIGSERIAL PRIMARY KEY,
    scholarship_id BIGINT       NOT NULL REFERENCES scholarships (id) ON DELETE CASCADE,
    course_group   VARCHAR(100) NOT NULL,
    CONSTRAINT uq_target_course UNIQUE (scholarship_id, course_group)
);

CREATE TABLE scholarship_priority_sectors (
    id             BIGSERIAL PRIMARY KEY,
    scholarship_id BIGINT       NOT NULL REFERENCES scholarships (id) ON DELETE CASCADE,
    sector         VARCHAR(100) NOT NULL,
    CONSTRAINT uq_priority_sector UNIQUE (scholarship_id, sector)
);

-- 5. Applications
CREATE TABLE applications (
    id               BIGSERIAL PRIMARY KEY,
    scholarship_id   BIGINT      NOT NULL REFERENCES scholarships (id),
    student_id       BIGINT      NOT NULL REFERENCES student_profiles (user_id),
    status           VARCHAR(20) NOT NULL DEFAULT 'DRAFT',
    submitted_at     TIMESTAMP,
    student_gwa      NUMERIC(4, 2),
    extracted_gwa    NUMERIC(4, 2),
    gwa_check_status VARCHAR(20) NOT NULL DEFAULT 'PENDING_CHECK',
    gwa_check_notes  VARCHAR(255),
    gwa_checked_at   TIMESTAMP,
    reviewed_by      BIGINT REFERENCES users (id),
    reviewed_at      TIMESTAMP,
    review_remarks   TEXT,
    created_at       TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at       TIMESTAMP
);

CREATE INDEX idx_applications_student_id ON applications (student_id);
CREATE INDEX idx_applications_scholarship_status ON applications (scholarship_id, status);
CREATE INDEX idx_applications_reviewed_by ON applications (reviewed_by);
CREATE UNIQUE INDEX uq_application_active ON applications (scholarship_id, student_id) WHERE deleted_at IS NULL;

CREATE TABLE application_documents (
    id                BIGSERIAL PRIMARY KEY,
    application_id    BIGINT       NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    requirement_id    BIGINT       NOT NULL REFERENCES scholarship_requirements (id),
    original_filename VARCHAR(255) NOT NULL,
    file_path         VARCHAR(255) NOT NULL,
    mime_type         VARCHAR(100),
    file_size_bytes   BIGINT       NOT NULL,
    extraction_status VARCHAR(20)  NOT NULL DEFAULT 'NOT_APPLICABLE',
    extracted_gwa     NUMERIC(4, 2),
    extraction_notes  VARCHAR(255),
    extracted_at      TIMESTAMP,
    uploaded_at       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at        TIMESTAMP,
    deleted_by        BIGINT REFERENCES users (id)
);

CREATE INDEX idx_app_documents_application_id ON application_documents (application_id);
CREATE INDEX idx_app_documents_requirement_id ON application_documents (requirement_id);
CREATE UNIQUE INDEX uq_application_document_active ON application_documents (application_id, requirement_id) WHERE deleted_at IS NULL;

CREATE TABLE application_essay_answers (
    id             BIGSERIAL PRIMARY KEY,
    application_id BIGINT    NOT NULL REFERENCES applications (id) ON DELETE CASCADE,
    prompt_id      BIGINT    NOT NULL REFERENCES scholarship_essay_prompts (id),
    answer_text    TEXT      NOT NULL,
    word_count     INTEGER   NOT NULL DEFAULT 0,
    created_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_essay_answer UNIQUE (application_id, prompt_id)
);

CREATE INDEX idx_essay_answers_prompt_id ON application_essay_answers (prompt_id);

-- 6. Audit Logs
CREATE TABLE audit_logs (
    id          BIGSERIAL PRIMARY KEY,
    actor_id    BIGINT REFERENCES users (id),
    actor_role  VARCHAR(20),
    actor_label VARCHAR(150),
    action      VARCHAR(50) NOT NULL,
    entity_type VARCHAR(30) NOT NULL,
    entity_id   BIGINT,
    old_values  JSONB,
    new_values  JSONB,
    remarks     VARCHAR(255),
    ip_address  VARCHAR(45),
    user_agent  VARCHAR(255),
    created_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_audit_logs_entity ON audit_logs (entity_type, entity_id);
CREATE INDEX idx_audit_logs_actor_id ON audit_logs (actor_id);
CREATE INDEX idx_audit_logs_created_at ON audit_logs (created_at);
