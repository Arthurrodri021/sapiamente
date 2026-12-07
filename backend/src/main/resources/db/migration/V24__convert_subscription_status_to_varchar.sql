-- subscriptions.status era subscription_status_enum (tipo nativo PostgreSQL).
-- Hibernate envia varchar e o banco rejeita o cast implícito. Converte para VARCHAR.
-- Script idempotente: seguro em bancos onde a conversão já foi feita manualmente.

ALTER TABLE subscriptions ALTER COLUMN status DROP DEFAULT;

ALTER TABLE subscriptions
    ALTER COLUMN status TYPE VARCHAR(50)
    USING status::TEXT;

ALTER TABLE subscriptions ALTER COLUMN status SET DEFAULT 'PENDING';

ALTER TABLE subscriptions DROP CONSTRAINT IF EXISTS chk_subscription_status;
ALTER TABLE subscriptions
    ADD CONSTRAINT chk_subscription_status
        CHECK (status IN ('PENDING', 'ACTIVE', 'CANCELLED', 'EXPIRED', 'INACTIVE', 'PAST_DUE'));

DROP TYPE IF EXISTS subscription_status_enum;
