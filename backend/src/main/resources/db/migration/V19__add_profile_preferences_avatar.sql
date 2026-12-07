-- Avatar do usuário armazenado no banco (1 por usuário, máx 1MB validado na aplicação).
CREATE TABLE IF NOT EXISTS user_avatars (
    user_id      UUID        PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    content_type VARCHAR(50) NOT NULL,
    data         BYTEA       NOT NULL,
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);

COMMENT ON TABLE user_avatars IS 'Foto de perfil do usuário (bytes + content type). Upsert por user_id.';
COMMENT ON COLUMN user_avatars.content_type IS 'MIME real detectado por magic bytes: image/jpeg | image/png | image/webp.';

-- Preferências do usuário (notificações, tema e configurações de simulado).
CREATE TABLE IF NOT EXISTS user_preferences (
    user_id             UUID        PRIMARY KEY REFERENCES users(user_id) ON DELETE CASCADE,
    notify_simulados    BOOLEAN     NOT NULL DEFAULT TRUE,
    notify_streak       BOOLEAN     NOT NULL DEFAULT TRUE,
    notify_achievements BOOLEAN     NOT NULL DEFAULT TRUE,
    dark_mode           BOOLEAN     NOT NULL DEFAULT FALSE,
    questions_per_exam  INT         NOT NULL DEFAULT 45,
    default_difficulty  VARCHAR(10) NOT NULL DEFAULT 'MEDIUM',
    focus_subjects      TEXT        NOT NULL DEFAULT '',
    updated_at          TIMESTAMPTZ NOT NULL DEFAULT now()
);

COMMENT ON TABLE user_preferences IS 'Preferências do usuário. Ausência de linha = defaults da aplicação.';
COMMENT ON COLUMN user_preferences.default_difficulty IS 'Valores: EASY | MEDIUM | HARD.';
COMMENT ON COLUMN user_preferences.focus_subjects IS 'Matérias de foco separadas por vírgula. Vazio = nenhuma.';

-- Maior streak já alcançado (estatística de perfil). Inicializa com o streak atual.
ALTER TABLE user_progress ADD COLUMN IF NOT EXISTS longest_streak INT NOT NULL DEFAULT 0;
UPDATE user_progress SET longest_streak = streak_days WHERE longest_streak < streak_days;

COMMENT ON COLUMN user_progress.longest_streak IS 'Maior sequência de dias de estudo já registrada (nunca regride).';
