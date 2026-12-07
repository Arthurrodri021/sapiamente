-- Datas das provas (ENEM, FUVEST, Etec…): cadastradas pelo admin; o aluno marca quais vai prestar.
-- Alimenta o popup de contagem regressiva ao entrar no app e o lembrete "prova chegando".
CREATE TABLE exam_events (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    name        VARCHAR(120) NOT NULL,                 -- "ENEM 2026 — 1º dia"
    exam_type   VARCHAR(40)  NOT NULL,                 -- família: ENEM, FUVEST, ETEC…
    event_date  DATE NOT NULL,
    details     VARCHAR(255),                          -- "Linguagens, Humanas e Redação · 13h30"
    active      BOOLEAN NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at  TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);
CREATE INDEX idx_exam_events_date ON exam_events (event_date);

CREATE TABLE user_exam_events (
    id             UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id        UUID NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    exam_event_id  UUID NOT NULL REFERENCES exam_events(id) ON DELETE CASCADE,
    created_at     TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    CONSTRAINT uq_user_exam_event UNIQUE (user_id, exam_event_id)
);

COMMENT ON TABLE exam_events IS 'Datas de provas (cadastro do admin) para contagem regressiva e lembretes.';
COMMENT ON TABLE user_exam_events IS 'Provas que o aluno marcou que vai prestar.';

-- Datas iniciais (editáveis no admin), conforme os guias do blog.
INSERT INTO exam_events (name, exam_type, event_date, details) VALUES
    ('ENEM 2026 — 1º dia', 'ENEM', DATE '2026-11-08', 'Redação, Linguagens e Ciências Humanas · 13h30'),
    ('ENEM 2026 — 2º dia', 'ENEM', DATE '2026-11-15', 'Ciências da Natureza e Matemática · 13h30'),
    ('FUVEST 2027 — 2ª fase (dia 1)', 'FUVEST', DATE '2026-12-06', 'Português e Redação'),
    ('FUVEST 2027 — 2ª fase (dia 2)', 'FUVEST', DATE '2026-12-07', 'Disciplinas específicas da carreira'),
    ('Vestibulinho Etec 1º sem. 2027', 'ETEC', DATE '2026-12-06', 'Prova às 13h30');
