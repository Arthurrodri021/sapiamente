-- Adiciona a FK de exam_attempts para exams, agora que a tabela exams existe (V7).
-- ON DELETE SET NULL preserva o histórico de tentativas mesmo se o exame for removido.

ALTER TABLE exam_attempts
    ADD CONSTRAINT fk_exam_attempts_exam_id
    FOREIGN KEY (exam_id) REFERENCES exams(exam_id) ON DELETE SET NULL;

COMMENT ON COLUMN exam_attempts.exam_id IS 'UUID do exame. SET NULL ao deletar o exame (histórico preservado).';
