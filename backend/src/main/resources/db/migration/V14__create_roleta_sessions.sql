CREATE TABLE roleta_sessions (
    id               UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id          UUID         NOT NULL REFERENCES users(user_id),
    trilha_id        VARCHAR(200) NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'IN_PROGRESS',
    diff             INT          NOT NULL DEFAULT 0,
    consecutivos     INT          NOT NULL DEFAULT 0,
    session_xp       INT          NOT NULL DEFAULT 0,
    session_coins    INT          NOT NULL DEFAULT 0,
    lives_remaining  INT          NOT NULL DEFAULT 5,
    total_answered   INT          NOT NULL DEFAULT 0,
    total_correct    INT          NOT NULL DEFAULT 0,
    abandoned        BOOLEAN      NOT NULL DEFAULT FALSE,
    started_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    finished_at      TIMESTAMP WITH TIME ZONE,
    created_at       TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_roleta_sessions_user_id ON roleta_sessions(user_id);
CREATE INDEX idx_roleta_sessions_user_trilha ON roleta_sessions(user_id, trilha_id, status);

COMMENT ON TABLE roleta_sessions IS 'Sessoes de pratica da Roleta de Questoes';

CREATE TABLE roleta_session_answers (
    id                     UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    session_id             UUID        NOT NULL REFERENCES roleta_sessions(id) ON DELETE CASCADE,
    question_id            UUID        NOT NULL REFERENCES questions(question_id),
    selected_option_id     UUID        NOT NULL REFERENCES answers(answer_id),
    correct                BOOLEAN     NOT NULL,
    difficulty             VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
    xp_earned              INT         NOT NULL DEFAULT 0,
    consecutivos_at_answer INT         NOT NULL DEFAULT 0,
    answered_at            TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_roleta_sa_session_id ON roleta_session_answers(session_id);

COMMENT ON TABLE roleta_session_answers IS 'Respostas individuais de cada sessao da Roleta';
