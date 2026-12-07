-- Continuidade de login web → app (item 5): o site logado gera um código de uso único que o
-- app troca pela sessão. Só o hash SHA-256 é guardado; expira em minutos e vale uma vez.
CREATE TABLE app_handoff_codes (
    id          UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    token_hash  VARCHAR(64) NOT NULL UNIQUE,
    user_id     UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    expires_at  TIMESTAMP WITH TIME ZONE NOT NULL,
    used_at     TIMESTAMP WITH TIME ZONE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_app_handoff_codes_expires ON app_handoff_codes(expires_at);
