-- Roletas gerenciadas pelo admin (tela "Roleta"). Coexistem com as trilhas virtuais
-- derivadas do subject das questoes: as novas roletas aparecem junto na listagem.
--
-- Cada roleta define nome/emoji/descricao/area, um gate FREE|PREMIUM e um modo de selecao
-- das questoes: por TAGS (roleta_trilha_tags) ou por QUESTOES especificas (roleta_trilha_questions).
-- plan_gate = FREE (todos) | PREMIUM (so assinantes). selection_mode = TAGS | QUESTIONS.
CREATE TABLE roleta_trilhas (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name           VARCHAR(120) NOT NULL,
    emoji          VARCHAR(16)  NOT NULL DEFAULT '📖',
    description    VARCHAR(400),
    area           VARCHAR(20),                                  -- LINGUAGENS|HUMANAS|EXATAS ou nulo (auto)
    plan_gate      VARCHAR(10)  NOT NULL DEFAULT 'FREE'  CHECK (plan_gate IN ('FREE', 'PREMIUM')),
    selection_mode VARCHAR(10)  NOT NULL                 CHECK (selection_mode IN ('TAGS', 'QUESTIONS')),
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    position       INTEGER      NOT NULL DEFAULT 0,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- Tags que definem a roleta (modo TAGS): questoes com qualquer uma destas tags entram.
CREATE TABLE roleta_trilha_tags (
    trilha_id UUID        NOT NULL REFERENCES roleta_trilhas(id) ON DELETE CASCADE,
    tag       VARCHAR(80) NOT NULL,
    PRIMARY KEY (trilha_id, tag)
);

-- Questoes escolhidas a dedo (modo QUESTIONS).
CREATE TABLE roleta_trilha_questions (
    trilha_id   UUID NOT NULL REFERENCES roleta_trilhas(id) ON DELETE CASCADE,
    question_id UUID NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    PRIMARY KEY (trilha_id, question_id)
);

CREATE INDEX idx_roleta_trilhas_active_position ON roleta_trilhas (active, position);

-- A metrica de "jogadas por roleta" agrupa roleta_sessions por trilha_id (que guarda o id da
-- roleta em texto). O indice atual lidera por user_id; este indice standalone acelera o group-by.
CREATE INDEX idx_roleta_sessions_trilha_id ON roleta_sessions (trilha_id);

COMMENT ON TABLE roleta_trilhas IS 'Roletas curadas pelo admin (coexistem com as trilhas por subject).';
