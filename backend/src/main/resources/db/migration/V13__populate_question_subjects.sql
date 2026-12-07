-- Popula o campo subject das questões do ENEM 2025 Dia 1
-- Estrutura oficial: Q01–Q45 = Linguagens, Q46–Q90 = Ciências Humanas
-- Questões de língua estrangeira (ESP/ING) pertencem à área de Linguagens

UPDATE questions
SET subject = CASE
    WHEN question_code LIKE '%\_ESP' OR question_code LIKE '%\_ING'
        THEN 'Linguagens, Códigos e suas Tecnologias'
    WHEN CAST(SPLIT_PART(question_code, '_', 5) AS INTEGER) BETWEEN 1 AND 45
        THEN 'Linguagens, Códigos e suas Tecnologias'
    WHEN CAST(SPLIT_PART(question_code, '_', 5) AS INTEGER) BETWEEN 46 AND 90
        THEN 'Ciências Humanas e suas Tecnologias'
    ELSE subject
END
WHERE exam_id IN (
    SELECT exam_id FROM exams WHERE year = 2025 AND exam_day = 1
);

-- Garante que question_tags reflete as mesmas áreas (completa os que estavam sem tag)
INSERT INTO question_tags (question_id, tag)
SELECT q.question_id, q.subject
FROM questions q
WHERE q.exam_id IN (SELECT exam_id FROM exams WHERE year = 2025 AND exam_day = 1)
  AND q.subject IS NOT NULL
  AND NOT EXISTS (
      SELECT 1 FROM question_tags qt
      WHERE qt.question_id = q.question_id
        AND LOWER(qt.tag) = LOWER(q.subject)
  );
