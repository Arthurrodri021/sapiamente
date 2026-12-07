-- Rastreio das imagens de questões enviadas ao Cloudflare R2 (Fase 7).
-- A RESOLUÇÃO da URL é por convenção no frontend (cdnBaseUrl/questions/CODE.jpg);
-- esta tabela serve para auditoria e limpeza (apagar os objetos ao excluir a prova).
-- storage_key = caminho no bucket (ex.: questions/CODE.jpg); UNIQUE => upsert por overwrite.
CREATE TABLE question_assets (
    id              UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    prova_upload_id UUID REFERENCES prova_uploads(upload_id) ON DELETE SET NULL,
    storage_key     VARCHAR(512) NOT NULL UNIQUE,
    content_type    VARCHAR(50)  NOT NULL,
    size_bytes      BIGINT       NOT NULL,
    sha256          VARCHAR(64),
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_question_assets_upload ON question_assets(prova_upload_id);

COMMENT ON TABLE question_assets IS 'Imagens de questões no R2; storage_key único permite overwrite idempotente. Resolução de URL é por convenção no frontend.';
