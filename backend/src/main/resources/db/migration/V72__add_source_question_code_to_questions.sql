-- questionCode original, exatamente como veio no JSON de import da prova.
-- O question_code gravado pode ser transformado no import (sufixo de cópia, prefixo de PDF,
-- geração {EXAM_CODE}-Q{n} quando ausente). Esta coluna preserva o valor original do JSON.
ALTER TABLE questions ADD COLUMN source_question_code VARCHAR(100);

-- Backfill: nas provas já existentes o question_code costuma ser o próprio questionCode do JSON
-- (import verbatim), então é o melhor valor disponível como origem.
UPDATE questions SET source_question_code = question_code WHERE source_question_code IS NULL;
