ALTER TABLE user_preferences
    ADD COLUMN digest_frequency VARCHAR(20) NOT NULL DEFAULT 'WEEKLY';
