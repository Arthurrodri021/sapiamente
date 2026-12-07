-- Ordem de exibição das questões independente do question_code.
--
-- O question_code das provas calibradas é o CO_ITEM do INEP (número interno do item, sem relação
-- com a posição da questão na prova). Ordenar por ele embaralhava a sequência e misturava as áreas.
-- A posição guarda a ordem REAL da prova (a ordem em que as questões vêm no JSON/PDF no import).
ALTER TABLE questions ADD COLUMN position INTEGER;

-- Backfill das provas já importadas: posição = ordem atual (por question_code) dentro de cada prova,
-- preservando o comportamento existente (a ordem real dessas provas não está no banco — só um novo
-- import a recupera). Provas reimportadas após esta migration recebem a posição correta da prova.
UPDATE questions q
SET position = sub.rn
FROM (
    SELECT question_id, row_number() OVER (PARTITION BY exam_id ORDER BY question_code) AS rn
    FROM questions
) sub
WHERE q.question_id = sub.question_id;

CREATE INDEX idx_questions_exam_position ON questions (exam_id, position);
