-- A importação gravou a MODALIDADE de aplicação ("Regular", "Digital", ...)
-- em exams.exam_type, que deveria conter a família da prova ("ENEM").
-- Efeitos do dado errado: combo de Prova exibia "Regular" e o
-- ScoreStrategyFactory (que compara exam_type = 'ENEM') usava correção simples
-- em vez da aproximação ENEM.
-- Correção: preservar a modalidade em application_type e normalizar exam_type.

ALTER TABLE exams ADD COLUMN IF NOT EXISTS application_type VARCHAR(100);

COMMENT ON COLUMN exams.application_type IS 'Modalidade de aplicação da prova (Regular | Digital | Reaplicação...), vinda da fonte de importação.';

UPDATE exams
SET application_type = exam_type
WHERE exam_code ILIKE 'enem%'
  AND exam_type IS DISTINCT FROM 'ENEM'
  AND application_type IS NULL;

UPDATE exams
SET exam_type = 'ENEM'
WHERE exam_code ILIKE 'enem%'
  AND exam_type IS DISTINCT FROM 'ENEM';
