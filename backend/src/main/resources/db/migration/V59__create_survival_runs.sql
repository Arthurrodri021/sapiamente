-- Dinâmica 3: Modo Sobrevivência (Morte Súbita Assíncrona).
-- Rodada de questões com dificuldade progressiva e 1 vida: o primeiro erro encerra a rodada.
-- Objetivo = maior sequência de acertos (ofensiva). O recorde do ciclo alimenta o board SURVIVAL
-- (ranking semanal, modo MAX). Questão servida uma por vez pelo servidor (sem expor gabarito).

CREATE TABLE survival_runs (
    run_id              UUID        PRIMARY KEY,
    user_id             UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    status              VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',  -- IN_PROGRESS | FINISHED
    streak              INTEGER     NOT NULL DEFAULT 0,
    current_question_id UUID,                                        -- questão pendente de resposta
    current_difficulty  VARCHAR(20),
    seen_question_ids   TEXT        NOT NULL DEFAULT '',             -- CSV de ids já servidos (anti-repetição)
    started_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at         TIMESTAMPTZ
);

-- Retomada da rodada em andamento do usuário.
CREATE INDEX idx_survival_user_status ON survival_runs (user_id, status);
