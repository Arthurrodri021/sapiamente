-- A entidade Exam (e o ExamService) sempre mapearam `duration` (minutos), mas a
-- coluna nunca existiu na tabela exams — o schema adotado via baseline diferia da
-- V7. Isso fazia GET /api/exams falhar com "não existe a coluna duration".
-- Adiciona a coluna para alinhar o ORM ao banco e permitir persistir a duração
-- das provas importadas via upload (AdminProvaService).
ALTER TABLE exams ADD COLUMN IF NOT EXISTS duration INTEGER;

COMMENT ON COLUMN exams.duration IS 'Duração da prova em minutos. NULL = não informada.';
