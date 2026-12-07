-- Desafios (metas/challenges) gerenciados pela Area do Administrador (tela Desafios).
-- Scaffold de CRUD admin: apenas a definicao dos desafios. O motor do aluno
-- (progresso por evento + recompensa) e a tabela user_challenges (user_id, challenge_id,
-- progress, completed_at) ficam para uma fase futura (fora deste escopo).
--
-- scope e goal_type sao enum-as-VARCHAR (convencao V23/V24/V28): a aplicacao valida os
-- valores contra catalogos. goal_type e um catalogo ABERTO para o motor futuro estender
-- sem migration.
CREATE TABLE challenges (
    challenge_id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    code         VARCHAR(60)  NOT NULL UNIQUE,
    title        VARCHAR(140) NOT NULL,
    description  VARCHAR(500),
    scope        VARCHAR(20)  NOT NULL,   -- DAILY | WEEKLY
    goal_type    VARCHAR(40)  NOT NULL,   -- ANSWER_QUESTIONS | FINISH_SIMULADO | CORRECT_STREAK | KEEP_STREAK
    goal_target  INTEGER      NOT NULL CHECK (goal_target > 0),
    reward_xp    INTEGER      NOT NULL DEFAULT 0 CHECK (reward_xp >= 0),
    reward_coins INTEGER      NOT NULL DEFAULT 0 CHECK (reward_coins >= 0),
    starts_at    DATE,                    -- nulo = ativo imediatamente
    ends_at      DATE,                    -- nulo = sem expiracao
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT chk_challenges_window CHECK (ends_at IS NULL OR starts_at IS NULL OR ends_at >= starts_at)
);

CREATE INDEX idx_challenges_active ON challenges (active, scope);

COMMENT ON TABLE challenges IS 'Desafios/metas (admin). Scaffold CRUD; motor do aluno e user_challenges sao fase futura.';
COMMENT ON COLUMN challenges.scope IS 'DAILY|WEEKLY (enum-as-VARCHAR, validado na aplicacao).';
COMMENT ON COLUMN challenges.goal_type IS 'Catalogo aberto de metas (validado na aplicacao); o motor futuro estende sem migration.';
