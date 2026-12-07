-- Mantém a estrutura do script de importação (import_inserts.sql):
--   1. Campo "option_text" presente em "questions" (campo auxiliar do JSON de origem).
--   2. Tabela de alternativas mantida como "answers" (nomenclatura do importador).
--   3. PK "answer_id" mantido conforme script do banco.
--   4. Campo "label" opcional (nullable) — importações via script não fornecem A/B/C/D/E.

CREATE TYPE question_type_enum AS ENUM ('single', 'multiple');
CREATE TYPE language_enum      AS ENUM ('pt_br', 'en', 'es');

CREATE TABLE exams (
    exam_id    UUID         PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_code  VARCHAR(100) NOT NULL UNIQUE,
    name       VARCHAR(255) NOT NULL,
    year       INTEGER,
    exam_type  VARCHAR(100),
    exam_day   INTEGER,
    created_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_exams_exam_code ON exams(exam_code);

COMMENT ON TABLE exams IS 'Provas importadas (ENEM, vestibulares, concursos, etc.).';
COMMENT ON COLUMN exams.exam_code IS 'Identificador externo da prova no JSON de origem.';
COMMENT ON COLUMN exams.exam_day IS 'Número do dia da prova (ex: 1 = Ciências Humanas + Linguagens no ENEM).';

CREATE TABLE exam_tags (
    exam_id UUID         NOT NULL REFERENCES exams(exam_id) ON DELETE CASCADE,
    tag     VARCHAR(100) NOT NULL,
    PRIMARY KEY (exam_id, tag)
);

COMMENT ON TABLE exam_tags IS 'Tags livres associadas a cada prova (ex: linguagens, humanas).';

CREATE TABLE questions (
    question_id   UUID               PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id       UUID               NOT NULL REFERENCES exams(exam_id) ON DELETE CASCADE,
    question_code VARCHAR(100)       NOT NULL UNIQUE,
    statement     TEXT,
    option_text   VARCHAR(100),
    language      language_enum      NOT NULL DEFAULT 'pt_br',
    question_type question_type_enum NOT NULL DEFAULT 'single',
    difficulty    VARCHAR(20)        NOT NULL DEFAULT 'MEDIUM',
    subject       VARCHAR(100),
    created_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at    TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT chk_question_difficulty CHECK (difficulty IN ('EASY', 'MEDIUM', 'HARD'))
);

CREATE INDEX idx_questions_exam_id ON questions(exam_id);

COMMENT ON TABLE questions IS 'Questões vinculadas a uma prova.';
COMMENT ON COLUMN questions.question_code IS 'Identificador externo da questão no JSON de origem.';
COMMENT ON COLUMN questions.option_text IS 'Campo auxiliar do JSON de origem — identifica língua/disciplina (ex: ingles, espanhol).';
COMMENT ON COLUMN questions.difficulty IS 'Dificuldade: EASY | MEDIUM | HARD. Usada na correção ENEM aproximada.';
COMMENT ON COLUMN questions.subject IS 'Matéria/área da questão (ex: Matemática, Física, História).';

CREATE TABLE question_tags (
    question_id UUID         NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    tag         VARCHAR(100) NOT NULL,
    PRIMARY KEY (question_id, tag)
);

COMMENT ON TABLE question_tags IS 'Tags livres associadas a cada questão (ex: equação, segunda guerra).';

CREATE TABLE answers (
    answer_id   UUID        PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id UUID        NOT NULL REFERENCES questions(question_id) ON DELETE CASCADE,
    label       VARCHAR(10),
    statement   TEXT        NOT NULL,
    is_correct  BOOLEAN     NOT NULL DEFAULT FALSE,
    position    INTEGER     NOT NULL DEFAULT 0,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_answers_question_id ON answers(question_id);

COMMENT ON TABLE answers IS 'Alternativas de cada questão.';
COMMENT ON COLUMN answers.answer_id IS 'UUID da alternativa.';
COMMENT ON COLUMN answers.label IS 'Rótulo da alternativa: A | B | C | D | E. Nullable — importações via script podem omitir.';
COMMENT ON COLUMN answers.is_correct IS 'TRUE para a alternativa correta. Para "multiple": pode haver mais de uma.';
COMMENT ON COLUMN answers.position IS 'Ordem de exibição da alternativa.';
