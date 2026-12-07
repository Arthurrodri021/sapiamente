-- Fale Conosco: mensagens enviadas pelos usuários (área pública) e respondidas pelo admin.
CREATE TABLE contact_messages (
    message_id  UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id     UUID REFERENCES users(user_id) ON DELETE SET NULL,  -- preenchido se o remetente estava logado
    name        VARCHAR(120) NOT NULL,
    email       VARCHAR(255) NOT NULL,
    topic       VARCHAR(60)  NOT NULL,
    message     VARCHAR(4000) NOT NULL,
    status      VARCHAR(20)  NOT NULL DEFAULT 'PENDING',  -- PENDING | ANSWERED
    reply       TEXT,
    replied_by  VARCHAR(255),                             -- e-mail do admin que respondeu
    replied_at  TIMESTAMPTZ,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX idx_contact_messages_status ON contact_messages (status, created_at DESC);

COMMENT ON TABLE contact_messages IS 'Mensagens de contato (Fale Conosco) enviadas pelos usuários; respondidas pelo admin por e-mail.';
