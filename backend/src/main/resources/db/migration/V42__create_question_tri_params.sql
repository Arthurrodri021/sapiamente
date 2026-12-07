-- Parâmetros TRI (a, b, c) por questão, carregados "à parte" (TRI_REGRAS §2.2) — ex.: dos
-- microdados do INEP. Só itens CALIBRATED entram no cálculo de θ (EAP). d_scale = o D usado
-- na calibração desse lote (TRI_REGRAS §1, REGRA D). area = área do ENEM (uma escala por área).
CREATE TABLE question_tri_params (
    id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    question_id UUID NOT NULL UNIQUE REFERENCES questions(question_id) ON DELETE CASCADE,
    param_a     DOUBLE PRECISION,
    param_b     DOUBLE PRECISION,
    param_c     DOUBLE PRECISION,
    d_scale     DOUBLE PRECISION NOT NULL DEFAULT 1.0,
    status      VARCHAR(20) NOT NULL DEFAULT 'CALIBRATED',
    area        VARCHAR(20),
    source      VARCHAR(160),
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_question_tri_params_area ON question_tri_params(area);

COMMENT ON TABLE question_tri_params IS 'Parâmetros TRI (a,b,c,D) por questão; status CALIBRATED/NOT_CALIBRATED/ANNULLED. Fonte separada (microdados INEP).';
