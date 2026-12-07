CREATE TABLE trail_nodes (
    trail_node_id SERIAL       PRIMARY KEY,
    code          VARCHAR(100) NOT NULL UNIQUE,
    label         VARCHAR(255) NOT NULL,
    position      INTEGER      NOT NULL,
    exam_type     VARCHAR(50)  NOT NULL DEFAULT 'GENERIC',
    active        BOOLEAN      NOT NULL DEFAULT TRUE
);

COMMENT ON TABLE trail_nodes IS 'Nodos (passos) das trilhas de aprendizado.';
COMMENT ON COLUMN trail_nodes.code IS 'Código único do nodo, referenciado pelo frontend.';
COMMENT ON COLUMN trail_nodes.position IS 'Ordem do nodo dentro da trilha (menor = primeiro).';
COMMENT ON COLUMN trail_nodes.exam_type IS 'Tipo de prova associado: ENEM | GENERIC.';

CREATE TABLE user_trail_progress (
    user_id       UUID        NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    trail_node_id INTEGER     NOT NULL REFERENCES trail_nodes(trail_node_id) ON DELETE CASCADE,
    state         VARCHAR(20) NOT NULL DEFAULT 'LOCKED',
    started_at    TIMESTAMP WITH TIME ZONE,
    completed_at  TIMESTAMP WITH TIME ZONE,
    PRIMARY KEY (user_id, trail_node_id),
    CONSTRAINT chk_trail_state CHECK (state IN ('LOCKED', 'CURRENT', 'DONE'))
);

CREATE INDEX idx_user_trail_user_id ON user_trail_progress(user_id);

COMMENT ON TABLE user_trail_progress IS 'Progresso do usuário em trilhas de estudo.';
COMMENT ON COLUMN user_trail_progress.state IS 'Estado: LOCKED | CURRENT | DONE.';

INSERT INTO trail_nodes (code, label, position, exam_type) VALUES
    ('simulado_geral',     'Simulado Geral',       1, 'ENEM'),
    ('historia_humanismo', 'História e Humanismo', 2, 'ENEM'),
    ('quimica_fisica',     'Química e Física',     3, 'ENEM'),
    ('calculo_i',          'Questões Cálculo I',   4, 'ENEM'),
    ('nivel_5',            'Nível 5',              5, 'ENEM');
