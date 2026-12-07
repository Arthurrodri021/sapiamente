-- Dinâmica 2: Maratona de Pontos Ilimitada (Grinding de Volume).
-- Sessão endless (sem teto de tentativas): cada acerto pontua BASE × multiplicador de combo
-- (consistência). Errar zera o combo, mas não encerra. Os pontos entram no board MARATHON de forma
-- CUMULATIVA (semanal, modo ADD). Questão servida uma por vez pelo servidor (sem expor gabarito).

CREATE TABLE marathon_sessions (
    session_id          UUID        PRIMARY KEY,
    user_id             UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    status              VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS',  -- IN_PROGRESS | ENDED
    combo               INTEGER     NOT NULL DEFAULT 0,              -- acertos consecutivos atuais
    session_points      BIGINT      NOT NULL DEFAULT 0,             -- pontos ganhos nesta sessão
    total_correct       INTEGER     NOT NULL DEFAULT 0,
    total_answered      INTEGER     NOT NULL DEFAULT 0,
    current_question_id UUID,                                        -- questão pendente de resposta
    seen_question_ids   TEXT        NOT NULL DEFAULT '',             -- CSV de ids servidos (anti-repetição)
    started_at          TIMESTAMPTZ NOT NULL DEFAULT now(),
    ended_at            TIMESTAMPTZ
);

-- Retomada da sessão em andamento do usuário.
CREATE INDEX idx_marathon_user_status ON marathon_sessions (user_id, status);
