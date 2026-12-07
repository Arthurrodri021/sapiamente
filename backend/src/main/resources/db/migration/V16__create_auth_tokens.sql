-- Persiste tokens de auth que antes ficavam em memória (ConcurrentHashMap).
-- Sobrevivem a restart e funcionam com múltiplas instâncias. Apenas o hash SHA-256 é guardado.

CREATE TABLE password_reset_tokens (
    id          UUID                     PRIMARY KEY DEFAULT gen_random_uuid(),
    token_hash  VARCHAR(64)              NOT NULL UNIQUE,
    email       VARCHAR(255)             NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at     TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_password_reset_tokens_hash ON password_reset_tokens(token_hash);

CREATE TABLE email_confirmation_tokens (
    id          UUID                     PRIMARY KEY DEFAULT gen_random_uuid(),
    token_hash  VARCHAR(64)              NOT NULL UNIQUE,
    email       VARCHAR(255)             NOT NULL,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at     TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_email_confirmation_tokens_hash ON email_confirmation_tokens(token_hash);

CREATE TABLE email_change_tokens (
    id            UUID                     PRIMARY KEY DEFAULT gen_random_uuid(),
    token_hash    VARCHAR(64)              NOT NULL UNIQUE,
    current_email VARCHAR(255)             NOT NULL,
    new_email     VARCHAR(255)             NOT NULL,
    expires_at    TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at       TIMESTAMP WITH TIME ZONE,
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_email_change_tokens_hash ON email_change_tokens(token_hash);

COMMENT ON TABLE password_reset_tokens     IS 'Tokens de recuperação de senha (hash SHA-256, uso único).';
COMMENT ON TABLE email_confirmation_tokens IS 'Tokens de confirmação de e-mail (hash SHA-256, uso único).';
COMMENT ON TABLE email_change_tokens       IS 'Tokens de alteração de e-mail (hash SHA-256, uso único).';
