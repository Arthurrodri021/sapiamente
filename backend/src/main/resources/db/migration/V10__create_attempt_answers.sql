-- Tabela de respostas por tentativa (implementada na Fase 4).
-- Registra qual alternativa o aluno selecionou para cada questão de uma tentativa.

CREATE TABLE attempt_answers (
    id                  UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    attempt_id          UUID        NOT NULL REFERENCES exam_attempts(id)       ON DELETE CASCADE,
    question_id         UUID        NOT NULL REFERENCES questions(question_id)  ON DELETE RESTRICT,
    selected_option_id  UUID        NOT NULL REFERENCES answers(answer_id)      ON DELETE RESTRICT,
    is_correct          BOOLEAN     NOT NULL DEFAULT FALSE,
    time_spent_seconds  INTEGER     NOT NULL DEFAULT 0,
    answered_at         TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_attempt_question UNIQUE (attempt_id, question_id)
);

CREATE INDEX idx_attempt_answers_attempt_id ON attempt_answers(attempt_id);

COMMENT ON TABLE attempt_answers IS 'Respostas do aluno por tentativa. Uma linha por questão respondida.';
COMMENT ON COLUMN attempt_answers.is_correct IS 'Desnormalizado: TRUE se selected_option_id for a alternativa correta.';
