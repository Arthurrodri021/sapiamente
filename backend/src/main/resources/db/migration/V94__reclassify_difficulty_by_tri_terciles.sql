-- Dificuldade das questões a partir da TRI oficial (parâmetro b do INEP), em TERÇOS POR ÁREA.
-- Antes, a dificuldade vinha do JSON importado (padrão MEDIUM quando ausente) e ~85% do acervo era
-- "Média". Agora, dentro de cada área (LC, CH, CN, MT), o 1/3 dos itens calibrados com menor b
-- vira EASY, o do meio MEDIUM e o 1/3 com maior b HARD — equilibrando a Trilha adaptativa e os
-- filtros. Itens sem parâmetro calibrado mantêm a dificuldade atual. Mesma regra do
-- QuestionDifficultyService (recalculado também a cada import de parâmetros TRI).
UPDATE questions q
SET difficulty = r.difficulty
FROM (
    SELECT question_id,
           CASE ntile(3) OVER (PARTITION BY area ORDER BY param_b, question_id)
               WHEN 1 THEN 'EASY'
               WHEN 2 THEN 'MEDIUM'
               ELSE 'HARD'
           END AS difficulty
    FROM question_tri_params
    WHERE status = 'CALIBRATED' AND param_b IS NOT NULL AND area IS NOT NULL
) r
WHERE q.question_id = r.question_id;
