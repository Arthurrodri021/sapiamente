-- Seleção de língua estrangeira em provas (ENEM/FUVEST): o aluno escolhe inglês ou
-- espanhol e só vê as questões da língua escolhida + as questões neutras (pt_br).
ALTER TABLE exams ADD COLUMN has_language_selection BOOLEAN NOT NULL DEFAULT FALSE;
COMMENT ON COLUMN exams.has_language_selection IS
    'Prova com seleção de língua estrangeira: aluno escolhe inglês (en) ou espanhol (es) ao iniciar.';

-- Língua escolhida na tentativa (en|es). NULL = prova sem seleção de língua.
ALTER TABLE exam_attempts ADD COLUMN selected_language VARCHAR(10);
COMMENT ON COLUMN exam_attempts.selected_language IS
    'Língua estrangeira escolhida na tentativa (en|es). NULL = prova sem seleção de língua.';
