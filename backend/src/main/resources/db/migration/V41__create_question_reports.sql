-- Denúncias de questões feitas pelos alunos (Fase 7 — moderação de conteúdo).
-- Uma linha por (questão, usuário): UNIQUE impede o mesmo aluno reportar a mesma questão
-- mais de uma vez (o report é "reaberto" no upsert). status OPEN entra na fila de moderação;
-- RESOLVED sai da fila (admin escolheu "Revisar"). "Remover" apaga a questão (cascata aqui).
CREATE TABLE question_reports (
    report_id   UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id UUID NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    user_id     UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    reason      VARCHAR(40) NOT NULL,
    comment     VARCHAR(500),
    status      VARCHAR(20) NOT NULL DEFAULT 'OPEN',
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    resolved_at TIMESTAMPTZ,
    CONSTRAINT uq_question_report_user UNIQUE (question_id, user_id)
);

CREATE INDEX idx_question_reports_status ON question_reports(status);

COMMENT ON TABLE question_reports IS 'Denúncias de questões (alunos). OPEN = fila de moderação; UNIQUE(question_id,user_id) = 1 por aluno.';
