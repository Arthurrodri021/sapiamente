-- Coleta de perfil (onboarding) + tutorial da roleta.
-- Área preferida e tipo de prova preferido direcionam a Roleta (prioriza/pré-seleciona).
ALTER TABLE user_preferences
    ADD COLUMN IF NOT EXISTS preferred_area       VARCHAR(20)  NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS preferred_exam_type  VARCHAR(50)  NOT NULL DEFAULT '',
    ADD COLUMN IF NOT EXISTS onboarding_completed  BOOLEAN     NOT NULL DEFAULT FALSE,
    ADD COLUMN IF NOT EXISTS roleta_tutorial_seen  BOOLEAN     NOT NULL DEFAULT FALSE;

COMMENT ON COLUMN user_preferences.preferred_area IS 'Área preferida na roleta: LINGUAGENS | HUMANAS | EXATAS. Vazio = nenhuma.';
COMMENT ON COLUMN user_preferences.preferred_exam_type IS 'Tipo de prova preferido (ENEM, FUVEST...). Vazio = nenhum.';
COMMENT ON COLUMN user_preferences.onboarding_completed IS 'Coleta de perfil pós-cadastro concluída.';
COMMENT ON COLUMN user_preferences.roleta_tutorial_seen IS 'Tutorial guiado da roleta já exibido.';
