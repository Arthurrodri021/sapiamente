-- Refresh tokens persistidos para permitir rotação, detecção de reuso e revogação (logout).
-- Apenas o hash SHA-256 do token é guardado. family_id agrupa a linhagem de rotações.

CREATE TABLE refresh_tokens (
    id          UUID                     PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID                     NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    token_hash  VARCHAR(64)              NOT NULL UNIQUE,
    family_id   UUID                     NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    revoked_at  TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_refresh_tokens_hash   ON refresh_tokens(token_hash);
CREATE INDEX idx_refresh_tokens_family ON refresh_tokens(family_id);
CREATE INDEX idx_refresh_tokens_user   ON refresh_tokens(user_id);

COMMENT ON TABLE refresh_tokens IS 'Refresh tokens com rotação; reuso de um token revogado invalida toda a família.';
