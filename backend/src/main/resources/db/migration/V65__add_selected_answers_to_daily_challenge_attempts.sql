-- Guarda as respostas do usuário no desafio do dia (formato "questionId:optionId,questionId:optionId"),
-- para permitir a revisão pós-conclusão (questões certas/erradas + explicação da alternativa).
ALTER TABLE daily_challenge_attempts ADD COLUMN selected_answers TEXT;
