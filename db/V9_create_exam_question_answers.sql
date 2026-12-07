CREATE TYPE question_type_enum AS ENUM ('single', 'multiple');
CREATE TYPE language_enum AS ENUM ('pt_br', 'en', 'es');

CREATE TABLE exams (
    exam_id        UUID     PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_code      VARCHAR(100) NOT NULL UNIQUE,
    name           VARCHAR(255) NOT NULL,
    year           INTEGER,
    exam_type      VARCHAR(100),
    exam_day       INTEGER,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE exam_tags (
    exam_id UUID NOT NULL REFERENCES exams(exam_id) ON DELETE CASCADE,
    tag     VARCHAR(100) NOT NULL,
    PRIMARY KEY (exam_id, tag)
);

CREATE TABLE questions (
    question_id UUID     PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id     UUID     NOT NULL REFERENCES exams(exam_id) ON DELETE CASCADE,
    question_code VARCHAR(100) NOT NULL UNIQUE,
    statement   TEXT,
    option_text VARCHAR(255),
    language    language_enum NOT NULL DEFAULT 'pt_br',
    question_type question_type_enum NOT NULL DEFAULT 'single',
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE TABLE question_tags (
    question_id UUID NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    tag         VARCHAR(100) NOT NULL,
    PRIMARY KEY (question_id, tag)
);

CREATE TABLE answers (
    answer_id   UUID     PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id UUID     NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    statement   TEXT NOT NULL,
    is_correct  BOOLEAN  NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_exams_exam_code ON exams(exam_code);
CREATE INDEX idx_questions_exam_id ON questions(exam_id);
CREATE INDEX idx_answers_question_id ON answers(question_id);

COMMENT ON TABLE exams IS 'Registros de provas importados da fonte JSON.';
COMMENT ON COLUMN exams.exam_id IS 'UUID chave primária para a prova.';
COMMENT ON COLUMN exams.exam_code IS 'Identificador externo da prova no JSON.';
COMMENT ON COLUMN exams.name IS 'Nome da prova.';
COMMENT ON COLUMN exams.year IS 'Ano da prova.';
COMMENT ON COLUMN exams.exam_type IS 'Tipo de prova conforme o JSON.';
COMMENT ON COLUMN exams.exam_day IS 'Número do dia da prova.';
COMMENT ON COLUMN exams.created_at IS 'Timestamp de criação do registro.';
COMMENT ON COLUMN exams.updated_at IS 'Timestamp de atualização do registro.';

COMMENT ON TABLE exam_tags IS 'Tags associadas a cada prova.';
COMMENT ON COLUMN exam_tags.exam_id IS 'Referência para a prova.';
COMMENT ON COLUMN exam_tags.tag IS 'Valor da tag da prova.';

COMMENT ON TABLE questions IS 'Questões relacionadas às provas.';
COMMENT ON COLUMN questions.question_id IS 'UUID chave primária para a questão.';
COMMENT ON COLUMN questions.exam_id IS 'Referência para a prova pai.';
COMMENT ON COLUMN questions.question_code IS 'Identificador externo da questão no JSON.';
COMMENT ON COLUMN questions.statement IS 'Texto ou enunciado da questão.';
COMMENT ON COLUMN questions.option_text IS 'Campo extra de opção vindo do JSON.';
COMMENT ON COLUMN questions.language IS 'Idioma da questão.';
COMMENT ON COLUMN questions.question_type IS 'Tipo da questão: single ou multiple.';
COMMENT ON COLUMN questions.created_at IS 'Timestamp de criação do registro.';
COMMENT ON COLUMN questions.updated_at IS 'Timestamp de atualização do registro.';

COMMENT ON TABLE question_tags IS 'Tags associadas a cada questão.';
COMMENT ON COLUMN question_tags.question_id IS 'Referência para a questão.';
COMMENT ON COLUMN question_tags.tag IS 'Valor da tag da questão.';

COMMENT ON TABLE answers IS 'Opções de resposta para as questões.';
COMMENT ON COLUMN answers.answer_id IS 'UUID chave primária para a resposta.';
COMMENT ON COLUMN answers.question_id IS 'Referência para a questão pai.';
COMMENT ON COLUMN answers.statement IS 'Texto da resposta.';
COMMENT ON COLUMN answers.is_correct IS 'Indica se esta resposta está correta.';
COMMENT ON COLUMN answers.created_at IS 'Timestamp de criação do registro.';
