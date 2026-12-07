-- Enum separado do user_status_enum: assinaturas têm ciclo de vida próprio.
CREATE TYPE subscription_status_enum AS ENUM (
    'PENDING',
    'ACTIVE',
    'CANCELLED',
    'EXPIRED',
    'INACTIVE'
);

CREATE TABLE subscriptions (
    subscription_id          UUID                     PRIMARY KEY DEFAULT gen_random_uuid(),
    user_id                  UUID                     NOT NULL REFERENCES users(user_id) ON DELETE CASCADE,
    plan_id                  VARCHAR(50)              NOT NULL REFERENCES plans(plan_id),
    provider                 VARCHAR(50)              NOT NULL DEFAULT 'MOCK',
    provider_subscription_id VARCHAR(255),
    status                   subscription_status_enum NOT NULL DEFAULT 'PENDING',
    started_at               TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    expires_at               TIMESTAMP WITH TIME ZONE,
    cancelled_at             TIMESTAMP WITH TIME ZONE,
    created_at               TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now(),
    updated_at               TIMESTAMP WITH TIME ZONE NOT NULL DEFAULT now()
);

CREATE INDEX idx_subscriptions_user_id ON subscriptions(user_id);
CREATE INDEX idx_subscriptions_status  ON subscriptions(status);

COMMENT ON TABLE subscriptions IS 'Assinaturas dos usuários com provedores de pagamento.';
COMMENT ON COLUMN subscriptions.subscription_id IS 'UUID da assinatura.';
COMMENT ON COLUMN subscriptions.provider IS 'Provedor: ASAAS | STRIPE | MERCADOPAGO | MOCK.';
COMMENT ON COLUMN subscriptions.status IS 'Status: PENDING | ACTIVE | CANCELLED | EXPIRED | INACTIVE.';
COMMENT ON COLUMN subscriptions.provider_subscription_id IS 'ID da assinatura no provedor externo (webhook de confirmação).';
COMMENT ON COLUMN subscriptions.expires_at IS 'Data de expiração prevista. NULL = sem expiração (ex: plano vitalício).';
COMMENT ON COLUMN subscriptions.cancelled_at IS 'Preenchido quando status = CANCELLED.';
