-- Filtro de conteúdo (disciplina) do desafio: quando preenchido, o motor de progresso só conta
-- eventos de questões cujo subject casa com este valor (ex.: "responder 10 questões de Matemática").
-- NULL = qualquer conteúdo (comportamento anterior). Aplica-se às metas baseadas em questão
-- (ANSWER_QUESTIONS, CORRECT_STREAK); metas de simulado/ofensiva ignoram o filtro.
ALTER TABLE challenges ADD COLUMN content_filter VARCHAR(120);
