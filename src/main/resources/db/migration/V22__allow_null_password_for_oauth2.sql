-- ============================================================================
-- V22: Allow nullable password on account table for Google OAuth2 accounts
-- ============================================================================
ALTER TABLE account
    ALTER COLUMN password DROP NOT NULL;
