-- users.status era user_status_enum (tipo nativo PostgreSQL).
-- Hibernate envia varchar e o banco rejeita o cast implícito. Converte para VARCHAR.
-- Script idempotente: seguro em bancos onde a conversão já foi feita manualmente.

ALTER TABLE users ALTER COLUMN status DROP DEFAULT;

ALTER TABLE users
    ALTER COLUMN status TYPE VARCHAR(20)
    USING status::TEXT;

ALTER TABLE users ALTER COLUMN status SET DEFAULT 'ACTIVE';

ALTER TABLE users DROP CONSTRAINT IF EXISTS chk_user_status;
ALTER TABLE users
    ADD CONSTRAINT chk_user_status CHECK (status IN ('ACTIVE', 'INACTIVE'));

DROP TYPE IF EXISTS user_status_enum;
