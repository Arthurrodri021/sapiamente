-- Tokens de push (FCM/APNs) dos dispositivos do usuario — usados pelo app mobile (Flutter)
-- para notificacoes de streak/metas. Uma linha por token de dispositivo; o token e unico
-- (upsert): se o mesmo dispositivo relogar com outra conta, o token migra para o novo usuario.
CREATE TABLE push_tokens (
    push_token_id UUID        PRIMARY KEY,
    user_id       UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    token         TEXT        NOT NULL,               -- token FCM (Android/Web) ou APNs (iOS)
    platform      VARCHAR(20) NOT NULL,               -- ANDROID | IOS | WEB
    device_id     VARCHAR(200),                        -- id opcional do dispositivo (dedupe por aparelho)
    created_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ NOT NULL DEFAULT now(),
    last_seen_at  TIMESTAMPTZ NOT NULL DEFAULT now(),  -- ultima vez que o app registrou este token
    CONSTRAINT uq_push_token UNIQUE (token)
);

-- Envio de push por usuario: busca todos os tokens ativos de um usuario.
CREATE INDEX idx_push_tokens_user ON push_tokens (user_id);
