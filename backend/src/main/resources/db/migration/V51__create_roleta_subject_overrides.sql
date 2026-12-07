-- Overrides das trilhas por disciplina (virtuais). Permitem ao admin customizar
-- nome, emoji, descricao e o gate FREE|PREMIUM de uma trilha que nasce do subject
-- das questoes, sem transforma-la numa roleta curada. A chave e o proprio subject.
CREATE TABLE roleta_subject_overrides (
    subject      VARCHAR(200) PRIMARY KEY,
    name         VARCHAR(120),
    emoji        VARCHAR(16),
    description  VARCHAR(400),
    plan_gate    VARCHAR(10)  NOT NULL DEFAULT 'FREE' CHECK (plan_gate IN ('FREE', 'PREMIUM')),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

COMMENT ON TABLE roleta_subject_overrides IS 'Customizacao (nome/emoji/plano) das trilhas por disciplina da roleta.';
