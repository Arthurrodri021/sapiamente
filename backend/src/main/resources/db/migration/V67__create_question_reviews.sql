-- "Revisar meus erros": fila de repeticao espacada (Leitner). Cada questao que o aluno erra em
-- qualquer fonte (simulado, trilha, desafios) entra aqui e volta pra revisao ate ser "dominada".
-- Uma linha por (usuario, questao).
CREATE TABLE question_reviews (
    review_id    UUID        PRIMARY KEY,
    user_id      UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    question_id  UUID        NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    box          SMALLINT    NOT NULL DEFAULT 1,      -- caixa de Leitner (1..5)
    next_due_at  TIMESTAMPTZ NOT NULL DEFAULT now(),  -- quando a questao volta pra revisao
    wrong_count  INTEGER     NOT NULL DEFAULT 0,
    last_source  VARCHAR(20),                          -- SIMULADO | TRILHA | DAILY | SURVIVAL | MARATHON
    mastered_at  TIMESTAMPTZ,                          -- preenchido quando sai da fila (dominada)
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uq_question_review_user_question UNIQUE (user_id, question_id)
);

-- Consulta da fila: pendentes (nao dominadas) por vencimento.
CREATE INDEX idx_question_reviews_due ON question_reviews (user_id, mastered_at, next_due_at);
