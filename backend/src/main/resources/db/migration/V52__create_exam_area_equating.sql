-- Coeficientes de equalização (linking) da nota TRI por prova × área.
--
-- A proficiência θ vira "nota bruta" = 500 + 100·θ, que está na MÉTRICA INTERNA da calibração —
-- não coincide com a escala oficial do INEP. A equalização é uma transformação linear por área:
--
--     nota_oficial ≈ slope · (500 + 100·θ) + intercept
--
-- Os coeficientes são específicos do caderno/edição e obtidos OFFLINE (script que regride a nota
-- oficial sobre a nota bruta numa amostra dos microdados — ver scripts/tri/gerar_equacao_enem.mjs).
-- Aqui guardamos só o resultado (poucas linhas por prova); o backend nunca processa o arquivo de
-- microdados de ~2 GB. Sem linha para a (prova, área), a nota TRI fica na métrica interna e é
-- rotulada como estimativa (não equalizada).
CREATE TABLE exam_area_equating (
    id         UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    exam_id    UUID             NOT NULL REFERENCES exams(exam_id) ON DELETE CASCADE,
    area       VARCHAR(8)       NOT NULL,                 -- LC | CH | CN | MT
    slope      DOUBLE PRECISION NOT NULL,
    intercept  DOUBLE PRECISION NOT NULL,
    r          DOUBLE PRECISION,                          -- correlação da regressão (qualidade)
    rmse       DOUBLE PRECISION,                          -- erro típico em pontos
    n_sample   INTEGER,                                   -- tamanho da amostra usada
    source     VARCHAR(255),                              -- origem (ex.: "ENEM 2025 AMARELO")
    created_at TIMESTAMPTZ      NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ      NOT NULL DEFAULT now(),
    UNIQUE (exam_id, area)
);

CREATE INDEX idx_exam_area_equating_exam ON exam_area_equating (exam_id);

COMMENT ON TABLE exam_area_equating IS 'Coeficientes de equalização (slope/intercept) da nota TRI por prova e área.';
