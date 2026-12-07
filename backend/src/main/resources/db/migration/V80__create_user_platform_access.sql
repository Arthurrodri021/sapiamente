-- Plataforma de acesso por usuário (painel admin): APP | WEB_MOBILE | WEB_DESKTOP.
-- Uma linha por (usuário, plataforma): primeira e última vez que o usuário usou aquela plataforma.
CREATE TABLE user_platform_access (
    id             UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    platform       VARCHAR(20) NOT NULL,
    first_seen_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    last_seen_at   TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_platform_access UNIQUE (user_id, platform),
    CONSTRAINT ck_user_platform_access_platform CHECK (platform IN ('APP', 'WEB_MOBILE', 'WEB_DESKTOP'))
);

CREATE INDEX idx_user_platform_access_last_seen ON user_platform_access(last_seen_at);
