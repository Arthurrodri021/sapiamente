-- FK para exams adicionada em V9 (após a tabela exams ser criada em V7).
-- exam_title desnormalizado para leitura rápida no dashboard sem JOIN.
CREATE TABLE exam_attempts (
    id              UUID          PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id         UUID          NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    exam_id         UUID,
    exam_title      VARCHAR(255),
    status          VARCHAR(20)   NOT NULL DEFAULT 'IN_PROGRESS',
    correct_answers INTEGER       NOT NULL DEFAULT 0,
    total_questions INTEGER       NOT NULL DEFAULT 0,
    percentage      NUMERIC(5, 2) NOT NULL DEFAULT 0.00,
    started_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    finished_at     TIMESTAMP WITH TIME ZONE,
    created_at      TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT chk_attempt_status CHECK (status IN ('IN_PROGRESS', 'FINISHED', 'ABANDONED'))
);

CREATE INDEX idx_exam_attempts_user_id     ON exam_attempts(user_id);
CREATE INDEX idx_exam_attempts_user_status ON exam_attempts(user_id, status);

COMMENT ON TABLE exam_attempts IS 'Tentativas de simulado dos usuários. FK exam_id adicionada em V9.';
COMMENT ON COLUMN exam_attempts.exam_id IS 'UUID do exame. FK enforced em V9. NULL em tentativas de simulados customizados.';
COMMENT ON COLUMN exam_attempts.exam_title IS 'Título desnormalizado para dashboard sem JOIN.';
COMMENT ON COLUMN exam_attempts.status IS 'Status: IN_PROGRESS | FINISHED | ABANDONED.';
COMMENT ON COLUMN exam_attempts.percentage IS 'Percentual de acerto calculado ao finalizar.';
