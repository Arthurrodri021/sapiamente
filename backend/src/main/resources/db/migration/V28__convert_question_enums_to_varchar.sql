-- questions.language e questions.question_type eram enums nativos do PostgreSQL.
-- Hibernate envia varchar e o banco rejeita o cast implícito (mesmo motivo de V21/V22).
-- Converte para VARCHAR para que a entidade Question possa mapeá-los e o upload de
-- provas consiga persistir idioma/tipo vindos do JSON.

ALTER TABLE questions ALTER COLUMN language DROP DEFAULT;
ALTER TABLE questions
    ALTER COLUMN language TYPE VARCHAR(10)
    USING language::TEXT;
ALTER TABLE questions ALTER COLUMN language SET DEFAULT 'pt_br';
ALTER TABLE questions DROP CONSTRAINT IF EXISTS chk_question_language;
ALTER TABLE questions
    ADD CONSTRAINT chk_question_language CHECK (language IN ('pt_br', 'en', 'es'));

ALTER TABLE questions ALTER COLUMN question_type DROP DEFAULT;
ALTER TABLE questions
    ALTER COLUMN question_type TYPE VARCHAR(20)
    USING question_type::TEXT;
ALTER TABLE questions ALTER COLUMN question_type SET DEFAULT 'single';
ALTER TABLE questions DROP CONSTRAINT IF EXISTS chk_question_type;
ALTER TABLE questions
    ADD CONSTRAINT chk_question_type CHECK (question_type IN ('single', 'multiple'));

DROP TYPE IF EXISTS language_enum;
DROP TYPE IF EXISTS question_type_enum;
