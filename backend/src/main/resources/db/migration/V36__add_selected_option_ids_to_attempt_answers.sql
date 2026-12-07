-- Suporte a questões de múltipla escolha (questionType = 'multiple').
-- Uma resposta passa a poder conter VÁRIAS alternativas marcadas.
-- selected_option_id continua sendo a primeira marcada (compatibilidade / questão única);
-- selected_option_ids guarda o conjunto completo como CSV de UUIDs.
ALTER TABLE attempt_answers ADD COLUMN selected_option_ids VARCHAR(1024);

-- Backfill: respostas existentes (todas de escolha única) recebem o id já marcado.
UPDATE attempt_answers
   SET selected_option_ids = selected_option_id::text
 WHERE selected_option_ids IS NULL;
