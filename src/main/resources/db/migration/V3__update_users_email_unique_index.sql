-- =============================================================================
-- Enforce unique email across all non-permanently-deleted users (NONE & SOFT_DELETE).
-- Email can only be reused once the previous account is HARD_DELETE.
-- =============================================================================

DROP INDEX IF EXISTS uq_users_email_active;

CREATE UNIQUE INDEX uq_users_email_active
    ON users (LOWER(email))
    WHERE delete_stage <> 'HARD_DELETE';
