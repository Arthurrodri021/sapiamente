-- Corrige position e label de todas as alternativas.
-- O script de importação não setou esses campos (position = 0 para todas,
-- label = NULL), tornando a ordenação não-determinística no Hibernate.
-- Usa created_at como ordenação estável; ctid como desempate para inserções
-- do mesmo instante (batch inserts).

UPDATE answers a
SET
    position = sub.pos,
    label    = chr(65 + sub.pos)
FROM (
    SELECT
        answer_id,
        (ROW_NUMBER() OVER (
            PARTITION BY question_id
            ORDER BY created_at, ctid
        ) - 1)::int AS pos
    FROM answers
) sub
WHERE a.answer_id = sub.answer_id;
