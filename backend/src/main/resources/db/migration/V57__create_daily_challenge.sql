-- Dinâmica 1: Desafios Diários Limitados com Ranking Dedicado.
-- Um bloco fixo de N questões por dia (o MESMO para todos → ranking justo), 1 tentativa por
-- usuário/dia, ranqueado por precisão + velocidade (board DAILY_CHALLENGE, ciclo diário).

CREATE TABLE daily_challenges (
    challenge_date DATE        PRIMARY KEY,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- Questões do bloco do dia, na ordem (position). question_id sem FK (a prova pode ser editada/
-- removida; o bloco é efêmero por dia), como nas sessões da Trilha.
CREATE TABLE daily_challenge_questions (
    challenge_date DATE    NOT NULL REFERENCES daily_challenges(challenge_date) ON DELETE CASCADE,
    position       INTEGER NOT NULL,
    question_id    UUID    NOT NULL,
    PRIMARY KEY (challenge_date, position)
);

-- Uma tentativa por usuário/dia. started_at (relógio começa ao abrir) → time_ms server-side no submit.
CREATE TABLE daily_challenge_attempts (
    attempt_id     UUID        PRIMARY KEY,
    user_id        UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    challenge_date DATE        NOT NULL,
    started_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    finished_at    TIMESTAMPTZ,
    correct_count  INTEGER     NOT NULL DEFAULT 0,
    total          INTEGER     NOT NULL DEFAULT 0,
    time_ms        BIGINT      NOT NULL DEFAULT 0,
    score          BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT uq_daily_attempt_user_date UNIQUE (user_id, challenge_date)
);

CREATE INDEX idx_daily_attempt_date_score ON daily_challenge_attempts (challenge_date, score DESC);
