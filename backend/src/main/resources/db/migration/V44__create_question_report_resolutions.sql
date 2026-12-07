-- Histórico de moderação de questões reportadas.
-- Cada resolução (revisar/remover) grava um registro aqui ANTES de agir, com um snapshot
-- do enunciado/disciplina e a contagem de denúncias resolvidas. Como a ação "remover"
-- exclui a questão (e as denúncias em cascata), este histórico precisa ser independente:
-- não há FK para questions (a questão pode não existir mais).
CREATE TABLE question_report_resolutions (
    resolution_id  UUID PRIMARY KEY,
    question_id    UUID NOT NULL,
    statement      TEXT,
    subject        VARCHAR(120),
    reports_count  INTEGER NOT NULL DEFAULT 0,
    top_reason     VARCHAR(40),
    action         VARCHAR(20) NOT NULL,            -- REVISADO | REMOVIDO
    resolved_by    VARCHAR(255),                    -- e-mail do admin que resolveu
    resolved_at    TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_qrr_resolved_at ON question_report_resolutions (resolved_at DESC);
