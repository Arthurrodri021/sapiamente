-- Coleção de ícones (avatares de template): os 4 ícones iniciais são liberados para todos (definidos
-- no código, AvatarCatalog); os demais são GANHOS — hoje como prêmio diário (quarta = ícone novo;
-- sazonais só durante a época). Uma linha por ícone desbloqueado; ganhou, fica para sempre.
CREATE TABLE user_avatar_unlocks (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    avatar_id   VARCHAR(60) NOT NULL,                       -- id do AvatarCatalog (= nome do arquivo)
    source      VARCHAR(30) NOT NULL,                       -- DAILY_REWARD | ADMIN | ...
    unlocked_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_avatar_unlock UNIQUE (user_id, avatar_id)
);

COMMENT ON TABLE user_avatar_unlocks IS 'Ícones (avatares de template) desbloqueados por usuário.';
