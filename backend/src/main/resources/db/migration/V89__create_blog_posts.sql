-- Blog público da Sapiamente (artigos de estudo, ENEM, vestibulares, concursos e novidades).
-- Posts são cadastrados pelo admin (tela Conteúdo → Blog); esta migration NÃO tem seed.
--
-- status é enum-as-VARCHAR (convenção V23/V24/V28): DRAFT | PUBLISHED | SCHEDULED.
-- Visível ao público = status IN (PUBLISHED, SCHEDULED) AND published_at <= now().
-- category segue o catálogo fixo da aplicação (dicas|enem|vestibulares|concursos|novidades).
-- tags = CSV. search_text = título + resumo normalizados (minúsculas, sem acento), mantido
-- pela aplicação para a busca ser acento/caixa-insensível sem depender da extensão unaccent.
CREATE TABLE blog_posts (
    post_id          UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    slug             VARCHAR(160) NOT NULL UNIQUE,
    title            VARCHAR(200) NOT NULL,
    excerpt          VARCHAR(500),
    content          TEXT         NOT NULL DEFAULT '',
    cover_url        VARCHAR(500),
    category         VARCHAR(30)  NOT NULL,
    tags             VARCHAR(500),
    author_name      VARCHAR(120),
    status           VARCHAR(20)  NOT NULL DEFAULT 'DRAFT',
    published_at     TIMESTAMPTZ,
    reading_minutes  INTEGER      NOT NULL DEFAULT 1 CHECK (reading_minutes >= 1),
    seo_title        VARCHAR(200),
    seo_description  VARCHAR(320),
    search_text      VARCHAR(800) NOT NULL DEFAULT '',
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE INDEX idx_blog_posts_status_published ON blog_posts (status, published_at DESC);
CREATE INDEX idx_blog_posts_category ON blog_posts (category);

COMMENT ON TABLE blog_posts IS 'Artigos do blog público (admin). Sem seed.';
COMMENT ON COLUMN blog_posts.status IS 'DRAFT|PUBLISHED|SCHEDULED (enum-as-VARCHAR, validado na aplicação).';
COMMENT ON COLUMN blog_posts.search_text IS 'Título+resumo normalizados (minúsculas, sem acento) para a busca pública.';
