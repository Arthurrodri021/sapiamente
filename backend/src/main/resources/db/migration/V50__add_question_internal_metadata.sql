-- Metadados internos de questao (admin-only). NUNCA expostos ao aluno.
-- internal_note = observacao interna em texto livre.
-- question_metadata = pares chave-valor arbitrarios (ex.: competencia=C5).
-- A PK (question_id, meta_key) e o guard de dedupe (uma chave por questao).
-- ON DELETE CASCADE espelha question_tags: excluir a questao limpa os metadados.
ALTER TABLE questions ADD COLUMN internal_note TEXT;

CREATE TABLE question_metadata (
    question_id UUID         NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    meta_key    VARCHAR(100) NOT NULL,
    meta_value  VARCHAR(500),
    PRIMARY KEY (question_id, meta_key)
);

COMMENT ON TABLE question_metadata IS 'Metadados internos chave-valor da questao (admin-only, ex.: competencia=C5). Nunca exposto ao aluno.';
COMMENT ON COLUMN questions.internal_note IS 'Observacao interna da questao (admin-only). Nunca exposta ao aluno.';
